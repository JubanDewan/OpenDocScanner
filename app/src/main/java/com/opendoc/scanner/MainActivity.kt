package com.opendoc.scanner

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocScannerTheme
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.ThemeMode
import com.opendoc.scanner.core.model.UserPreferences
import com.opendoc.scanner.di.AppContainer
import com.opendoc.scanner.navigation.OpenDocAppShell
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var incomingOpenedDocId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as OpenDocApp).container

        handleExternalIntent(intent, container)

        lifecycleScope.launch {
            container.repository.purgeExpiredTrash(30)
        }

        setContent {
            val preferences by container.preferencesStore.preferencesFlow.collectAsState(initial = UserPreferences())
            val scope = rememberCoroutineScope()
            var isUnlocked by remember { mutableStateOf(false) }

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(preferences.preventScreenshots) {
                if (preferences.preventScreenshots) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            OpenDocScannerTheme(darkTheme = darkTheme) {
                if (preferences.appLockEnabled && !isUnlocked) {
                    AppLockGateScreen(
                        onVerifyPin = { pin ->
                            scope.launch {
                                val stored = container.preferencesStore.getAppLockPinHash()
                                if (stored == null || stored == OpenDocRepository.sha256(pin)) {
                                    isUnlocked = true
                                }
                            }
                        },
                        onBiometricUnlock = {
                            triggerBiometricUnlock { isUnlocked = true }
                        }
                    )
                } else {
                    OpenDocAppShell(
                        container = container,
                        preferences = preferences,
                        pendingOpenedDocId = incomingOpenedDocId,
                        onPendingDocHandled = { incomingOpenedDocId = null }
                    )
                }
            }
        }
    }

    private fun triggerBiometricUnlock(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuth = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) return

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock OpenDoc Scanner")
            .setSubtitle("Verify your identity to access local documents")
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalIntent(intent, (application as OpenDocApp).container)
    }

    private fun handleExternalIntent(intent: Intent?, container: AppContainer) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                lifecycleScope.launch {
                    container.intakeManager.importFile(uri, null).onSuccess { docId ->
                        incomingOpenedDocId = docId
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val uri = getParcelableUri(intent, Intent.EXTRA_STREAM) ?: return
                lifecycleScope.launch {
                    container.intakeManager.importFile(uri, null).onSuccess { docId ->
                        incomingOpenedDocId = docId
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = getParcelableUriList(intent, Intent.EXTRA_STREAM).orEmpty()
                if (uris.isNotEmpty()) {
                    lifecycleScope.launch {
                        container.intakeManager.importImages(uris, null).onSuccess { docId ->
                            incomingOpenedDocId = docId
                        }
                    }
                }
            }
        }
    }

    private fun getParcelableUri(intent: Intent, key: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key)
        }

    private fun getParcelableUriList(intent: Intent, key: String): ArrayList<Uri>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(key)
        }
}

@Composable
private fun AppLockGateScreen(
    onVerifyPin: (String) -> Unit,
    onBiometricUnlock: () -> Unit
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    var pin by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
            .padding(dimens.spaceXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("OpenDoc Scanner Locked", style = MaterialTheme.typography.headlineMedium, color = colors.onSurface)
        Spacer(Modifier.height(8.dp))
        Text("Enter your local PIN or unlock with device biometrics.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(8) },
            label = { Text("Vault PIN") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OpenDocPrimaryButton(
            label = "Unlock Vault",
            icon = OpenDocIcons.Lock,
            enabled = pin.length >= 4,
            onClick = { onVerifyPin(pin) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OpenDocSecondaryButton(
            label = "Unlock with Biometrics",
            onClick = onBiometricUnlock,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
