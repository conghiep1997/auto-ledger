package com.hipeteam.autoledger

import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.provider.Settings
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.hipeteam.autoledger.security.AppProtection
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hipeteam.autoledger.ui.theme.AutoLedgerTheme
import com.hipeteam.autoledger.ui.ledger.LedgerScreen
import com.hipeteam.autoledger.ui.ledger.LedgerViewModel
import com.hipeteam.autoledger.ui.transactions.IngestionViewModel

class MainActivity : ComponentActivity() {
    private val protection by lazy { AppProtection(this) }
    var lockEnabled by mutableStateOf(false)
        private set
    var screenProtected by mutableStateOf(false)
        private set
    var quickRecordRequested by mutableStateOf(false)
        private set
    private var unlocked by mutableStateOf(false)
    private var authMessage by mutableStateOf<String?>(null)
    private var authenticating by mutableStateOf(false)
    private var authentication: CancellationSignal? = null
    private var authenticationGeneration = 0L
    private var pendingAuthenticationSuccess: (() -> Unit)? = null

    private fun deliverAuthentication() {
        if (!isFinishing && !isDestroyed && hasWindowFocus() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            pendingAuthenticationSuccess?.let { success -> pendingAuthenticationSuccess = null; success() }
        }
    }

    private fun applyScreenProtection() {
        if (screenProtected || lockEnabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun setScreenProtection(value: Boolean) {
        try { protection.setScreen(value); screenProtected = value; applyScreenProtection() }
        catch (_: Exception) { authMessage = getString(R.string.security_save_failed) }
    }

    fun setAppLock(value: Boolean) {
        if (value) {
            if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
                authMessage = getString(R.string.security_need_device_lock); return
            }
            authenticate {
                try { protection.setLock(true); lockEnabled = true; unlocked = true; applyScreenProtection() }
                catch (_: Exception) { authMessage = getString(R.string.security_save_failed) }
            }
        } else {
            try { protection.setLock(false); lockEnabled = false; unlocked = false; applyScreenProtection() }
            catch (_: Exception) { authMessage = getString(R.string.security_save_failed) }
        }
    }

    private fun authenticate(onSuccess: () -> Unit) {
        if (authenticating) return
        authenticating = true
        authMessage = null
        pendingAuthenticationSuccess = null
        val generation = ++authenticationGeneration
        val signal = CancellationSignal().also { authentication = it }
        try {
            BiometricPrompt.Builder(this).setTitle(getString(R.string.security_unlock))
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                .build().authenticate(signal,mainExecutor,object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if(generation != authenticationGeneration || isDestroyed) return
                        authenticating = false
                        authentication = null
                        // Credential UI can stop this activity. Only expose finance after returning to its focused window.
                        pendingAuthenticationSuccess = onSuccess
                        deliverAuthentication()
                    }
                    override fun onAuthenticationError(errorCode: Int,errString: CharSequence) {
                        if(generation != authenticationGeneration || isDestroyed) return
                        authenticating = false; authentication = null
                        pendingAuthenticationSuccess = null
                        authMessage = getString(R.string.security_auth_failed)
                    }
                })
        } catch (_: Exception) {
            authenticating = false; authentication = null
            authMessage = getString(R.string.security_auth_failed)
        }
    }

    override fun onStop() {
        if (lockEnabled) unlocked = false
        super.onStop()
    }
    override fun onResume() { super.onResume(); deliverAuthentication() }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus) deliverAuthentication()
    }

    override fun onDestroy() {
        authenticationGeneration++
        pendingAuthenticationSuccess = null
        authentication?.cancel()
        super.onDestroy()
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_QUICK_RECORD) {
            quickRecordRequested = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == ACTION_QUICK_RECORD) {
            quickRecordRequested = true
        }
        lockEnabled = protection.lockEnabled
        screenProtected = protection.screenProtected
        applyScreenProtection()
        // Keep financial information out of the system's recent-apps preview.
        setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        val app = application as AutoLedgerApplication
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>,extras: CreationExtras): T {
                return when {
                    modelClass.isAssignableFrom(IngestionViewModel::class.java) -> IngestionViewModel(app.notifications,app.settings,app.captureStatus,extras.createSavedStateHandle(),app.captureConnected,app.captureWaiting,app::recoverCapturedNotifications,app.captureQuarantined) as T
                    modelClass.isAssignableFrom(LedgerViewModel::class.java) -> LedgerViewModel(app.ledger,app.notifications,app.settings,app.backup) as T
                    else -> error("Unknown ViewModel")
                }
            }
        }
        setContent {
            AutoLedgerTheme {
                val vm: IngestionViewModel = viewModel(factory = factory)
                val ledger: LedgerViewModel = viewModel(factory = factory)
                val holder = rememberSaveableStateHolder()
                if (lockEnabled && !unlocked) {
                    Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement = Arrangement.Center,horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(getString(R.string.security_locked),style = MaterialTheme.typography.headlineSmall)
                        Button(onClick = { authenticate { unlocked = true } },enabled = !authenticating) { Text(getString(R.string.security_unlock)) }
                        authMessage?.let { Text(it,color = MaterialTheme.colorScheme.error) }
                    }
                } else holder.SaveableStateProvider("ledger") {
                LedgerScreen(ledger,vm,
                    hasAccess = { NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName) },
                    openAccess = {
                        try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                        catch (_: android.content.ActivityNotFoundException) {
                            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,"package:$packageName".toUri())) }
                            catch (_: Exception) { authMessage = getString(R.string.compat_settings_unavailable) }
                        }
                        catch (_: SecurityException) { authMessage = getString(R.string.compat_settings_unavailable) }
                    },
                    openQuickRecord = quickRecordRequested,
                    onQuickRecordHandled = { quickRecordRequested = false })
                authMessage?.let { message -> AlertDialog(onDismissRequest = { authMessage = null },text = { Text(message) },
                    confirmButton = { TextButton(onClick = { authMessage = null }) { Text(getString(R.string.ui_ong)) } }) }
                }
            }
        }
    }

    companion object {
        const val ACTION_QUICK_RECORD = "com.hipeteam.autoledger.action.QUICK_RECORD"
    }
}
