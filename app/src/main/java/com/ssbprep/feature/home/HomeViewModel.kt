package com.ssbprep.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.data.auth.AuthState
import com.ssbprep.core.data.db.AttemptDao
import com.ssbprep.core.data.db.AttemptEntity
import com.ssbprep.core.data.news.NewsRepository
import com.ssbprep.core.data.prefs.AppPrefs
import com.ssbprep.core.data.prefs.Countdown
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.model.Catalog
import com.ssbprep.core.model.Entitlements
import com.ssbprep.core.model.TestType
import com.ssbprep.feature.practice.PracticeViewModel
import com.ssbprep.feature.practice.SetState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class NewsHeadline(val title: String, val source: String, val link: String, val time: String)

data class UpNext(val test: TestType, val set: Int)

data class HomeUi(
    val greeting: String = "Hello",
    val firstName: String = "",
    /** Uploaded avatar bytes or the Google photo URL. */
    val photo: Any? = null,
    val initial: String = "S",
    val countdown: Countdown? = null,
    val daysLeft: Long? = null,
    val dateText: String = "",
    val upNext: UpNext? = null,
    val streakDays: Int = 0,
    val testsDone: Int = 0,
    val setsOpen: Int = 2,
    val news: List<NewsHeadline> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    auth: AuthRepository,
    users: UserRepository,
    private val prefs: AppPrefs,
    dao: AttemptDao,
    private val newsRepo: NewsRepository,
) : ViewModel() {

    private val news = MutableStateFlow<List<NewsHeadline>>(emptyList())

    val ui: StateFlow<HomeUi> = combine(
        combine(auth.authState, users.avatar()) { a, av -> a to av },
        prefs.settings, dao.observeAll(), users.entitlements(), news,
    ) { (a, avatar), settings, attempts, ent, n ->
        val user = (a as? AuthState.SignedIn)?.user
        val cd = settings.countdown
        val today = LocalDate.now()
        HomeUi(
            greeting = greeting(),
            firstName = user?.firstName ?: "",
            photo = avatar ?: user?.photoUrl,
            initial = user?.initial ?: "S",
            countdown = cd,
            daysLeft = cd?.let { ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(it.epochDay)) },
            dateText = cd?.let { LocalDate.ofEpochDay(it.epochDay).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")) } ?: "",
            upNext = upNext(ent, attempts),
            streakDays = streak(attempts),
            testsDone = attempts.count { it.finishedAt != null },
            setsOpen = ent.openSetCount,
            news = n.take(3),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUi())

    val allNews: StateFlow<List<NewsHeadline>> = news

    init { refreshNews() }

    fun refreshNews(force: Boolean = false) {
        viewModelScope.launch {
            news.value = newsRepo.latest(force).map { NewsHeadline(it.title, it.source, it.link, relative(it.publishedAt)) }
        }
    }

    fun saveCountdown(label: String, epochDay: Long) = viewModelScope.launch {
        prefs.setCountdown(Countdown(label.ifBlank { "SSB" }, epochDay))
        com.ssbprep.widget.CountdownWidget.refresh(appContext)
    }
    fun clearCountdown() = viewModelScope.launch {
        prefs.setCountdown(null)
        com.ssbprep.widget.CountdownWidget.refresh(appContext)
    }

    private fun greeting(): String {
        val h = LocalTime.now().hour
        return when {
            h < 12 -> "Good morning"
            h < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    private fun relative(millis: Long?): String {
        if (millis == null) return ""
        val hours = ChronoUnit.HOURS.between(Instant.ofEpochMilli(millis), Instant.now())
        return when {
            hours < 1 -> "Just now"
            hours < 24 -> "${hours}h ago"
            hours < 48 -> "Yesterday"
            else -> "${hours / 24}d ago"
        }
    }

    companion object {
        /** Consecutive days (ending today or yesterday) with at least one finished test. */
        fun streak(attempts: List<AttemptEntity>, zone: ZoneId = ZoneId.systemDefault()): Int {
            val days = attempts.mapNotNull { it.finishedAt }.map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.toSet()
            var day = LocalDate.now(zone)
            if (day !in days) day = day.minusDays(1)
            var count = 0
            while (day in days) { count++; day = day.minusDays(1) }
            return count
        }

        /** First open (unlocked, not yet completed) set, going TAT1 → WAT1 → SRT1 → TAT2 … */
        fun upNext(ent: Entitlements, attempts: List<AttemptEntity>): UpNext? {
            val tests = listOf(TestType.TAT, TestType.WAT, TestType.SRT)
            for (set in 1..Catalog.MAX_SET) for (t in tests) {
                if (PracticeViewModel.setStates(t, ent, attempts)[set - 1] == SetState.Open) return UpNext(t, set)
            }
            return null
        }
    }
}
