package com.ssbprep

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.initialize
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SSBPrepApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Firebase.initialize(this)
        // App Check: Play Integrity in release; the debug provider (debug builds only) prints a token
        // to Logcat that must be registered in the Firebase console.
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            if (BuildConfig.DEBUG) debugAppCheckFactory() else PlayIntegrityAppCheckProviderFactory.getInstance(),
        )
        FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = !BuildConfig.DEBUG
        com.ssbprep.core.payments.RazorpayCheckout.preload(this)
    }

    /** Loaded reflectively so the debug provider never ships in release builds. */
    private fun debugAppCheckFactory(): com.google.firebase.appcheck.AppCheckProviderFactory =
        Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
            .getMethod("getInstance").invoke(null) as com.google.firebase.appcheck.AppCheckProviderFactory
}
