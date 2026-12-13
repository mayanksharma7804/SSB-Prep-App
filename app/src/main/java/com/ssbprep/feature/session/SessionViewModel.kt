package com.ssbprep.feature.session

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ssbprep.core.data.content.ContentLockedException
import com.ssbprep.core.data.content.PracticeContentRepository
import com.ssbprep.core.data.content.TatPicture
import com.ssbprep.core.data.db.AttemptDao
import com.ssbprep.core.data.db.AttemptEntity
import com.ssbprep.core.data.prefs.AppPrefs
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.model.Gender
import com.ssbprep.core.model.PracticeMode
import com.ssbprep.core.model.TestType
import com.ssbprep.core.model.Timings
import com.ssbprep.core.navigation.SessionRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

enum class Phase { Loading, Locked, Error, Briefing, Running, Done }
enum class Step { TatView, TatWrite, Word, Situation, Sdt }

data class TestResult(val test: TestType, val answered: Int, val total: Int, val attemptId: Long)

data class SessionUi(
    val phase: Phase = Phase.Loading,
    val error: String? = null,
    val isDossier: Boolean = false,
    val setNumber: Int = 1,
    val tests: List<TestType> = emptyList(),
    val testIndex: Int = 0,
    val mode: PracticeMode = PracticeMode.Timed,
    val answerInApp: Boolean = false,
    val paused: Boolean = false,
    val genderNotice: String? = null,
    // Running
    val step: Step = Step.TatView,
    val itemIndex: Int = 0,
    val itemCount: Int = 0,
    val remainingMs: Long = 0,
    val stepTotalMs: Long = 0,
    val picture: TatPicture? = null,
    val prompt: String = "",
    val response: String = "",
    val sdtHeadings: List<String> = emptyList(),
    val sdtResponses: List<String> = emptyList(),
    // Done
    val results: List<TestResult> = emptyList(),
    val dossierRunId: Long? = null,
) {
    val test: TestType? get() = tests.getOrNull(testIndex)
    val timed: Boolean get() = mode == PracticeMode.Timed
    val progress: Float get() = if (stepTotalMs > 0) remainingMs.toFloat() / stepTotalMs else 1f
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val content: PracticeContentRepository,
    private val dao: AttemptDao,
    private val prefs: AppPrefs,
    private val users: UserRepository,
    private val json: Json,
) : ViewModel() {

    private val route = savedState.toRoute<SessionRoute>()
    private val isDossier = route.test == null
    private val tests = if (isDossier) listOf(TestType.TAT, TestType.WAT, TestType.SRT, TestType.SDT) else listOf(TestType.from(route.test!!))

    private val _ui = MutableStateFlow(
        SessionUi(
            isDossier = isDossier,
            setNumber = route.set,
            tests = tests,
            mode = PracticeMode.Timed,
            genderNotice = if (route.gender == Gender.Female.name)
                "Female-specific TAT pictures are coming soon. For now you'll practise with the standard set — the test format is identical." else null,
        ),
    )
    val ui: StateFlow<SessionUi> = _ui

    private var pictures: List<TatPicture> = emptyList()
    private var words: List<String> = emptyList()
    private var situations: List<String> = emptyList()
    private val responses = mutableMapOf<TestType, MutableList<String>>()
    private val attemptIds = mutableMapOf<TestType, Long>()
    private var startedAt = 0L
    private val runId: Long? = if (isDossier) System.currentTimeMillis() else null
    private val results = mutableListOf<TestResult>()

    private var timerJob: Job? = null
    private var deadline = 0L
    private var soundOn = true
    /** Debug "fast timers" multiplier. Declared before init: load() may set it synchronously there. */
    private var speed = 1
    private val tone: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        try {
            val settings = prefs.settings.first()
            soundOn = settings.soundOn
            speed = if (settings.fastTimers) 100 else 1
            _ui.update { it.copy(answerInApp = settings.answerInApp) }
            val ent = users.entitlements().first()
            if (!ent.isUnlocked(route.set)) {
                _ui.update { it.copy(phase = Phase.Locked) }
                return
            }
            if (TestType.TAT in tests) pictures = content.tatPictures(route.set).let { all -> all.dropLast(1).shuffled() + all.last() }
            if (TestType.WAT in tests) words = content.words(route.set).shuffled()
            if (TestType.SRT in tests) situations = content.situations(route.set)
            tests.forEach { t -> responses[t] = MutableList(itemCountFor(t)) { "" } }
            _ui.update { it.copy(phase = Phase.Briefing, sdtHeadings = content.sdtHeadings) }
        } catch (e: ContentLockedException) {
            _ui.update { it.copy(phase = Phase.Locked) }
        } catch (e: Exception) {
            _ui.update { it.copy(phase = Phase.Error, error = e.message ?: "Couldn't load this set.") }
        }
    }

    private fun promptsFor(t: TestType): List<String> = when (t) {
        TestType.TAT -> pictures.map { content.pictureId(it) }
        TestType.WAT -> words
        TestType.SRT -> situations
        TestType.SDT -> content.sdtHeadings
    }

    private fun itemCountFor(t: TestType) = when (t) {
        TestType.TAT -> pictures.size
        TestType.WAT -> words.size
        TestType.SRT -> situations.size
        TestType.SDT -> content.sdtHeadings.size
    }

    // ---------------------------------------------------------------------------------------
    // Briefing

    fun setMode(mode: PracticeMode) { if (!isDossier) _ui.update { it.copy(mode = mode) } }

    fun setAnswerInApp(on: Boolean) {
        _ui.update { it.copy(answerInApp = on) }
        viewModelScope.launch { prefs.setAnswerInApp(on) }
    }

    fun start() {
        val t = _ui.value.test ?: return
        startedAt = System.currentTimeMillis()
        viewModelScope.launch {
            attemptIds[t] = dao.insert(
                AttemptEntity(
                    test = t.code, setNumber = route.set, mode = _ui.value.mode.name, startedAt = startedAt,
                    itemCount = itemCountFor(t), dossierRunId = runId,
                    promptsJson = json.encodeToString(promptsFor(t)),
                ),
            )
        }
        _ui.update { it.copy(phase = Phase.Running, itemIndex = 0, itemCount = itemCountFor(t), paused = false) }
        when (t) {
            TestType.TAT -> showTat(0)
            TestType.WAT -> showWord(0)
            TestType.SRT -> {
                showSituation(0)
                if (_ui.value.timed) runTimer(Timings.SRT_TOTAL_MS) { finishTest() }
            }
            TestType.SDT -> {
                _ui.update { it.copy(step = Step.Sdt, sdtResponses = responses[TestType.SDT]!!.toList()) }
                if (_ui.value.timed) runTimer(Timings.SDT_TOTAL_MS) { finishTest() } else stopTimer()
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // TAT

    private fun showTat(i: Int) {
        beep()
        _ui.update { it.copy(step = Step.TatView, itemIndex = i, picture = pictures[i], response = responses[TestType.TAT]!![i]) }
        if (_ui.value.timed) runTimer(Timings.TAT_VIEW_MS) { startWriting() } else stopTimer()
    }

    /** Hides the picture and starts the 4-minute writing phase. */
    fun startWriting() {
        beep()
        _ui.update { it.copy(step = Step.TatWrite) }
        if (_ui.value.timed) runTimer(Timings.TAT_WRITE_MS) { next() } else stopTimer()
    }

    // ---------------------------------------------------------------------------------------
    // WAT / SRT

    private fun showWord(i: Int) {
        beep()
        _ui.update { it.copy(step = Step.Word, itemIndex = i, prompt = words[i], response = responses[TestType.WAT]!![i]) }
        if (_ui.value.timed) runTimer(Timings.WAT_WORD_MS) { next() } else stopTimer()
    }

    private fun showSituation(i: Int) {
        _ui.update { it.copy(step = Step.Situation, itemIndex = i, prompt = situations[i], response = responses[TestType.SRT]!![i]) }
    }

    fun onResponse(text: String) {
        val s = _ui.value
        val t = s.test ?: return
        val clipped = text.take(if (t == TestType.TAT) 2500 else 400)
        responses[t]?.set(s.itemIndex, clipped)
        _ui.update { it.copy(response = clipped) }
        autosave()
    }

    private var autosaveJob: kotlinx.coroutines.Job? = null

    /**
     * Saves typed answers while the candidate writes (1 s after the last keystroke), so nothing is
     * lost if the app is closed or the phone restarts mid-test. The attempt stays "unfinished" until
     * the test ends; History shows it and its answers either way.
     */
    private fun autosave(delayMs: Long = 1_000) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(delayMs)
            persistProgress()
        }
    }

    private suspend fun persistProgress() {
        val s = _ui.value
        val t = s.test ?: return
        if (s.phase != Phase.Running) return
        val id = attemptIds[t] ?: return
        val list = responses[t].orEmpty()
        dao.get(id)?.takeIf { it.finishedAt == null }?.let {
            dao.update(it.copy(responsesJson = json.encodeToString(list), answeredCount = list.count { r -> r.isNotBlank() }, reachedIndex = maxOf(it.reachedIndex, s.itemIndex)))
        }
    }

    fun onSdtResponse(index: Int, text: String) {
        val list = responses[TestType.SDT] ?: return
        list[index] = text.take(1500)
        _ui.update { it.copy(sdtResponses = list.toList()) }
        autosave()
    }

    /** Advances to the next item, or finishes the test after the last one. */
    fun next() {
        autosave(0)
        val s = _ui.value
        val last = s.itemIndex >= s.itemCount - 1
        when (s.test) {
            TestType.TAT -> if (last) finishTest() else showTat(s.itemIndex + 1)
            TestType.WAT -> if (last) finishTest() else showWord(s.itemIndex + 1)
            TestType.SRT -> if (last) finishTest() else showSituation(s.itemIndex + 1)
            else -> finishTest()
        }
    }

    fun previous() {
        val s = _ui.value
        if (s.test == TestType.SRT && s.itemIndex > 0) showSituation(s.itemIndex - 1)
    }

    // ---------------------------------------------------------------------------------------
    // Finish / exit

    fun finishTest() {
        autosaveJob?.cancel()
        stopTimer()
        val s = _ui.value
        val t = s.test ?: return
        val list = responses[t].orEmpty()
        val answered = list.count { it.isNotBlank() }
        val pendingSave = autosaveJob
        viewModelScope.launch {
            pendingSave?.join() // never let a late autosave overwrite the finished attempt
            val id = attemptIds[t] ?: return@launch
            dao.get(id)?.let {
                dao.update(it.copy(finishedAt = System.currentTimeMillis(), responsesJson = json.encodeToString(list), answeredCount = answered, reachedIndex = s.itemCount))
            }
            results += TestResult(t, answered, s.itemCount, id)
            val nextIndex = s.testIndex + 1
            if (nextIndex < tests.size) {
                _ui.update { it.copy(phase = Phase.Briefing, testIndex = nextIndex, paused = false) }
            } else {
                beep(long = true)
                _ui.update { it.copy(phase = Phase.Done, results = results.toList(), dossierRunId = runId) }
            }
        }
    }

    fun pause() {
        if (_ui.value.phase != Phase.Running || _ui.value.paused) return
        _ui.update { it.copy(paused = true) }
    }

    fun resume() {
        if (!_ui.value.paused) return
        deadline = SystemClock.elapsedRealtime() + _ui.value.remainingMs
        _ui.update { it.copy(paused = false) }
    }

    /** Saves progress so far (as an unfinished attempt) when the user quits midway. */
    fun saveAndExit(onDone: () -> Unit) {
        autosaveJob?.cancel()
        stopTimer()
        val s = _ui.value
        val t = s.test
        viewModelScope.launch {
            if (s.phase == Phase.Running && t != null) {
                val id = attemptIds[t]
                val list = responses[t].orEmpty()
                if (id != null) dao.get(id)?.let {
                    dao.update(it.copy(responsesJson = json.encodeToString(list), answeredCount = list.count { r -> r.isNotBlank() }, reachedIndex = s.itemIndex))
                }
            }
            onDone()
        }
    }

    // ---------------------------------------------------------------------------------------
    // Timer — deadline-based so it stays accurate; pausing freezes the remaining time.

    private fun runTimer(fullMs: Long, onExpire: () -> Unit) {
        val totalMs = fullMs / speed
        timerJob?.cancel()
        deadline = SystemClock.elapsedRealtime() + totalMs
        _ui.update { it.copy(remainingMs = totalMs, stepTotalMs = totalMs) }
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(100)
                if (_ui.value.paused) continue
                val left = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
                _ui.update { it.copy(remainingMs = left) }
                if (left == 0L) {
                    onExpire()
                    break
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        _ui.update { it.copy(remainingMs = 0, stepTotalMs = 0) }
    }

    private fun beep(long: Boolean = false) {
        if (!soundOn) return
        runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, if (long) 600 else 150) }
    }

    override fun onCleared() {
        timerJob?.cancel()
        tone?.release()
    }
}
