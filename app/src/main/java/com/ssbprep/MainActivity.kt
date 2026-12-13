package com.ssbprep

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.activity.viewModels
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.data.auth.AuthState
import com.ssbprep.core.data.prefs.AppPrefs
import com.ssbprep.core.data.prefs.Settings
import com.ssbprep.core.designsystem.theme.SSBPrepTheme
import com.ssbprep.core.navigation.AppNavHost
import com.ssbprep.feature.auth.AuthScreen
import com.ssbprep.feature.auth.VerifyEmailScreen
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.ssbprep.core.payments.RazorpayCheckout

@HiltViewModel
class RootViewModel @Inject constructor(val auth: AuthRepository, prefs: AppPrefs) : ViewModel() {
    val authState: StateFlow<AuthState> = auth.authState.stateIn(viewModelScope, SharingStarted.Eagerly, AuthState.Loading)
    val settings: StateFlow<Settings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity(), PaymentResultWithDataListener {
    private val root: RootViewModel by viewModels()
    @Inject lateinit var razorpay: RazorpayCheckout

    // Razorpay Checkout reports to the Activity that opened it; the repository re-verifies server-side.
    override fun onPaymentSuccess(paymentId: String?, data: PaymentData?) = razorpay.onSuccess(paymentId, data)
    override fun onPaymentError(code: Int, response: String?, data: PaymentData?) = razorpay.onError(code, response)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Hold the splash until we know whether the user is signed in (avoids a login-screen flash).
        splash.setKeepOnScreenCondition { root.authState.value == AuthState.Loading || root.settings.value == null }

        setContent {
            val auth by root.authState.collectAsStateWithLifecycle()
            val settings by root.settings.collectAsStateWithLifecycle()
            SSBPrepTheme(mode = settings?.themeMode ?: com.ssbprep.core.designsystem.theme.ThemeMode.System) {
                Crossfade(targetState = auth::class, label = "auth") { _ ->
                    when (val a = auth) {
                        AuthState.Loading -> Unit
                        AuthState.SignedOut -> {
                            var legal by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                            if (legal) {
                                androidx.activity.compose.BackHandler { legal = false }
                                com.ssbprep.feature.profile.LegalScreen(onBack = { legal = false })
                            } else {
                                AuthScreen(onOpenLegal = { legal = true })
                            }
                        }
                        is AuthState.NeedsVerification -> VerifyEmailScreen(a.user.email, root.auth)
                        is AuthState.SignedIn -> AppNavHost()
                    }
                }
            }
        }
    }
}
