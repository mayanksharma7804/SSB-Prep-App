package com.ssbprep.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.billing.BillingRepository
import com.ssbprep.core.data.db.AttemptDao
import com.ssbprep.core.data.db.AttemptEntity
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.model.Catalog
import com.ssbprep.core.model.Entitlements
import com.ssbprep.core.model.TestType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SetState { Done, Open, Locked }

data class TestCardUi(val test: TestType, val sets: List<SetState>)

data class PracticeUi(
    val loading: Boolean = true,
    val tests: List<TestCardUi> = emptyList(),
    val entitlements: Entitlements = Entitlements(),
    val nextLockedSet: Int? = 3,
    val nextSetPrice: String = "₹50",
    val dossiersDone: Int = 0,
    val attemptsDone: Int = 0,
)

@HiltViewModel
class PracticeViewModel @Inject constructor(
    users: UserRepository,
    dao: AttemptDao,
    private val billing: BillingRepository,
) : ViewModel() {

    val ui: StateFlow<PracticeUi> = combine(users.entitlements(), dao.observeAll(), billing.prices) { ent, attempts, prices ->
        val next = ent.nextLockedSet
        PracticeUi(
            loading = false,
            tests = listOf(TestType.TAT, TestType.WAT, TestType.SRT).map { t -> TestCardUi(t, setStates(t, ent, attempts)) },
            entitlements = ent,
            nextLockedSet = next,
            nextSetPrice = next?.let { prices[it] } ?: "₹50",
            dossiersDone = attempts.filter { it.dossierRunId != null && it.test == TestType.SDT.code && it.finishedAt != null }.size,
            attemptsDone = attempts.count { it.finishedAt != null },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PracticeUi())

    init {
        viewModelScope.launch {
            billing.loadProducts()
            billing.restore()
        }
    }

    companion object {
        fun setStates(t: TestType, ent: Entitlements, attempts: List<AttemptEntity>): List<SetState> =
            (1..Catalog.MAX_SET).map { set ->
                when {
                    !ent.isUnlocked(set) -> SetState.Locked
                    attempts.any { it.test == t.code && it.setNumber == set && it.finishedAt != null } -> SetState.Done
                    else -> SetState.Open
                }
            }
    }
}
