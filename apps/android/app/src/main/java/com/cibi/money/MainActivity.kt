package com.cibi.money

import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.ExistingWorkPolicy
import com.cibi.money.ui.MoneyScreen
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val app get() = application as MoneyApplication
    private val preferences by lazy { getSharedPreferences("cmon-lock", MODE_PRIVATE) }
    private var ownerId by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var message by mutableStateOf<String?>(null)
    private var locked by mutableStateOf(false)
    private var lockEnabled by mutableStateOf(false)
    private var unlockRetry by mutableStateOf(false)
    private var unlockRequested = false
    private var signingIn = false

    private val credentialResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) unlockSucceeded() else unlockRetry = true
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        lockEnabled = preferences.getBoolean("enabled", false)
        val client = app.supabase
        if (client == null) {
            loading = false
        } else {
            lifecycleScope.launch {
                client.auth.sessionStatus.collect { status ->
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val user = status.session.user?.id ?: client.auth.currentUserOrNull()?.id
                            if (ownerId == null &&
                                !signingIn &&
                                lockEnabled &&
                                preferences.getString("owner-id", null) == user &&
                                lockDue()
                            ) {
                                locked = true
                            }
                            ownerId = user
                            preferences.edit().putString("owner-id", user).apply()
                            if (signingIn) rememberUnlock()
                            signingIn = false
                            loading = false
                            if (user != null) {
                                app.money.scheduleSync(ExistingWorkPolicy.KEEP)
                                app.money.scheduleReminders()
                            }
                            maybeAutoUnlock()
                        }
                        is SessionStatus.NotAuthenticated -> {
                            ownerId = null
                            locked = false
                            loading = false
                            preferences.edit().remove("owner-id").apply()
                        }
                        SessionStatus.Initializing -> loading = true
                        is SessionStatus.RefreshFailure -> {
                            ownerId = preferences.getString("owner-id", null)
                            locked = lockEnabled && ownerId != null && lockDue()
                            loading = false
                            message = "Offline. Changes will sync when the connection returns."
                            maybeAutoUnlock()
                        }
                    }
                }
            }
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        if (ownerId != null) app.money.scheduleSync(ExistingWorkPolicy.KEEP)
                        delay(60_000)
                    }
                }
            }
        }
        setContent {
            MoneyScreen(
                configured = client != null,
                loading = loading,
                busy = busy,
                ownerId = ownerId,
                locked = locked,
                lockEnabled = lockEnabled,
                unlockRetry = unlockRetry,
                message = message,
                repository = if (client != null) app.money else null,
                onSignIn = ::signIn,
                onSignOut = ::signOut,
                onUnlock = ::unlock,
                onLockChanged = ::changeLockSetting,
                onMessage = { message = it },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        if (lockEnabled && ownerId != null && !locked && lockDue()) {
            locked = true
            unlockRequested = false
        }
    }

    override fun onResume() {
        super.onResume()
        maybeAutoUnlock()
    }

    private fun signIn(
        email: String,
        password: String,
    ) {
        val client = app.supabase ?: return
        lifecycleScope.launch {
            busy = true
            message = null
            signingIn = true
            try {
                client.auth.signInWith(Email) {
                    this.email = email.trim()
                    this.password = password
                }
            } catch (_: Exception) {
                signingIn = false
                message = "Sign-in failed. Check your email, password, and connection."
            } finally {
                busy = false
            }
        }
    }

    private fun signOut() {
        val client = app.supabase ?: return
        val user = ownerId ?: return
        lifecycleScope.launch {
            if (app.money.pendingCount(user) > 0) {
                message = "Wait for pending money changes to sync before signing out."
                return@launch
            }
            busy = true
            try {
                client.auth.signOut()
                getSystemService(NotificationManager::class.java).cancelAll()
            } catch (_: Exception) {
                message = "Could not sign out. Try again."
            } finally {
                busy = false
            }
        }
    }

    private fun changeLockSetting(enabled: Boolean) {
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (enabled && !keyguard.isDeviceSecure) {
            message = "Set a phone screen lock before enabling Cmon lock."
            return
        }
        lockEnabled = enabled
        preferences.edit().putBoolean("enabled", enabled).apply()
        if (enabled) rememberUnlock()
        message = if (enabled) "Cmon will ask for your fingerprint once every 72 hours." else null
    }

    private fun maybeAutoUnlock() {
        if (loading || ownerId == null || !locked || unlockRequested || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        unlockRequested = true
        unlock()
    }

    private fun unlock() {
        unlockRetry = false
        val allowed =
            if (Build.VERSION.SDK_INT >= 30) {
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            } else {
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            }
        if (BiometricManager.from(this).canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS) {
            val prompt =
                BiometricPrompt(
                    this,
                    ContextCompat.getMainExecutor(this),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlockSucceeded()

                        override fun onAuthenticationError(
                            errorCode: Int,
                            errString: CharSequence,
                        ) {
                            if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) useDeviceCredential() else unlockRetry = true
                        }
                    },
                )
            val info =
                BiometricPrompt.PromptInfo
                    .Builder()
                    .setTitle("Unlock Cmon")
                    .setAllowedAuthenticators(allowed)
            if (Build.VERSION.SDK_INT < 30) info.setNegativeButtonText("Use screen lock")
            prompt.authenticate(info.build())
        } else {
            useDeviceCredential()
        }
    }

    private fun useDeviceCredential() {
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val intent = keyguard.createConfirmDeviceCredentialIntent("Unlock Cmon", "Confirm your phone screen lock")
        if (intent == null) {
            message = "Set a phone screen lock to unlock Cmon."
            unlockRetry = true
        } else {
            credentialResult.launch(intent)
        }
    }

    private fun unlockSucceeded() {
        locked = false
        unlockRequested = false
        unlockRetry = false
        message = null
        rememberUnlock()
    }

    private fun lockDue() = unlockDue(preferences.getLong("unlocked-at", 0L))

    private fun rememberUnlock() = preferences.edit().putLong("unlocked-at", System.currentTimeMillis()).apply()
}
