package com.kaamwalikhata.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.ui.KhataRoot
import com.kaamwalikhata.app.ui.LanguageScreen
import com.kaamwalikhata.app.ui.LockScreen
import com.kaamwalikhata.app.ui.theme.KhataTheme
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val locked = mutableStateOf(true)
    private var stoppedAt = 0L
    /** Where a notification asked to open (today, month or backup). */
    val openRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) locked.value = savedInstanceState.getBoolean("locked", true)
        openRequest.value = intent?.getStringExtra(com.kaamwalikhata.app.notify.Reminders.EXTRA_OPEN)
        val c = container
        setContent {
            KhataTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val settings by c.settings.collectAsStateWithLifecycle()
                    val scope = rememberCoroutineScope()
                    val s = settings ?: return@Surface
                    val needLock = s.lockOn && locked.value && canLock()
                    LaunchedEffect(needLock) {
                        if (needLock) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            authenticate()
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }
                    when {
                        !s.languageChosen -> LanguageScreen { lang ->
                            scope.launch {
                                c.settingsStore.setLanguage(lang)
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
                            }
                        }
                        needLock -> LockScreen(onUnlock = { authenticate() })
                        else -> Box(Modifier.fillMaxSize()) {
                            KhataRoot(
                                openRequest = openRequest.value,
                                onOpenHandled = { openRequest.value = null },
                                onLockTurnedOn = { locked.value = false },
                                onLanguage = { lang ->
                                    scope.launch {
                                        c.settingsStore.setLanguage(lang)
                                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
                                        com.kaamwalikhata.app.notify.Reminders.createChannels(applicationContext)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(com.kaamwalikhata.app.notify.Reminders.EXTRA_OPEN)?.let { openRequest.value = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("locked", locked.value)
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > RELOCK_AFTER_MS && !isChangingConfigurations) {
            locked.value = true
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    private fun canLock(): Boolean =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    private fun authenticate() {
        if (!canLock()) {
            locked.value = false
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked.value = false
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lock_title))
            .setSubtitle(getString(R.string.lock_prompt))
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    companion object {
        private const val RELOCK_AFTER_MS = 5 * 60 * 1000L
    }
}
