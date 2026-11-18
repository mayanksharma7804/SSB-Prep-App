package com.ssbprep.feature.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.ssbprep.core.billing.BillingRepository
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.data.auth.AuthState
import com.ssbprep.core.data.content.PracticeContentRepository
import com.ssbprep.core.data.db.AttemptDao
import com.ssbprep.core.data.prefs.AppPrefs
import com.ssbprep.core.data.prefs.Settings
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.designsystem.theme.ThemeMode
import com.ssbprep.core.model.AppUser
import com.ssbprep.core.model.Entitlements
import com.ssbprep.core.model.StaffRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

data class ProfileUi(
    val user: AppUser? = null,
    val settings: Settings = Settings(),
    val entitlements: Entitlements = Entitlements(),
    val role: StaffRole = StaffRole.None,
    val uploadingPhoto: Boolean = false,
    val busy: Boolean = false,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val users: UserRepository,
    private val prefs: AppPrefs,
    private val billing: BillingRepository,
    private val dao: AttemptDao,
    private val content: PracticeContentRepository,
    private val functions: FirebaseFunctions,
) : ViewModel() {

    private val uploading = MutableStateFlow(false)
    private val busy = MutableStateFlow(false)
    private val role = MutableStateFlow(StaffRole.None)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages: SharedFlow<String> = _messages

    val ui: StateFlow<ProfileUi> = combine(auth.authState, prefs.settings, users.entitlements(), uploading, combine(busy, role) { b, r -> b to r }) { a, s, e, up, br ->
        ProfileUi((a as? AuthState.SignedIn)?.user, s, e, br.second, up, br.first)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUi())

    init { viewModelScope.launch { role.value = auth.staffRole(forceRefresh = true) } }

    fun changePhoto(uri: Uri) = viewModelScope.launch {
        uploading.value = true
        runCatching { users.uploadAvatar(uri) }
            .onSuccess { _messages.emit("Profile photo updated") }
            .onFailure { _messages.emit("Couldn't update photo. Please try again.") }
        uploading.value = false
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { prefs.setTheme(mode) }
    fun setSound(on: Boolean) = viewModelScope.launch { prefs.setSound(on) }

    fun restorePurchases() = viewModelScope.launch {
        busy.value = true
        billing.restore()
        busy.value = false
        _messages.emit("Purchases restored")
    }

    fun signOut() = viewModelScope.launch {
        clearLocal()
        auth.signOut()
    }

    fun deleteAccount() = viewModelScope.launch {
        busy.value = true
        try {
            if (!auth.isRecentLogin()) {
                _messages.emit("For your security, please sign in again, then delete your account.")
                clearLocal(); auth.signOut()
                return@launch
            }
            functions.getHttpsCallable("deleteAccount").call().await()
            clearLocal()
            auth.signOut()
        } catch (e: FirebaseFunctionsException) {
            _messages.emit(
                if (e.message?.contains("requires-recent-login") == true) "For your security, please sign in again, then delete your account."
                else "Couldn't delete your account right now. Please try again.",
            )
        } catch (e: Exception) {
            _messages.emit("Couldn't delete your account right now. Please try again.")
        } finally {
            busy.value = false
        }
    }

    /** Practice history and paid content caches are tied to the signed-in user. */
    private suspend fun clearLocal() {
        dao.clear()
        content.clearCache()
    }
}
