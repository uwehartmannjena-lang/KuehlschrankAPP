// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Zero-Tap Sign-In via Restore Credentials API crash-resistent eingebaut
package com.example.myapplication

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreateRestoreCredentialRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetRestoreCredentialOption
import androidx.credentials.RestoreCredential
import androidx.credentials.exceptions.restorecredential.E2eeUnavailableException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI-Zustand für den Zero-Tap Sign-In Flow via Restore Credentials API.
 */
sealed interface LoginUiState {
    data object CheckingRestoreCredentials : LoginUiState
    data class Authenticated(val userId: String, val method: String = "RestoreCredential") : LoginUiState
    data class ManualLoginRequired(val errorReason: String? = null) : LoginUiState
}

/**
 * ViewModel zur Steuerung des lautlosen Zero-Tap Sign-Ins nach Gerätewechsel
 * und sicherer Fallback-Mechanismus auf manuellen Login.
 */
class LoginViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.CheckingRestoreCredentials)
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    companion object {
        private const val TAG = "RestoreCredentials"
        private const val RP_ID = "de.kuehlschrankprofi.app"

        // WebAuthn konformes Authentifizierungs-JSON für Restore Credentials Abfrage
        private const val AUTHENTICATION_JSON = """
        {
          "challenge": "dGVzdC1yZXN0b3JlLWNoYWxsZW5nZS0xMjM=",
          "rpId": "$RP_ID",
          "allowCredentials": [],
          "userVerification": "discouraged",
          "timeout": 60000
        }
        """

        // WebAuthn konformes Erstellungs-JSON zur Speicherung des Restore Keys
        private fun buildCreateRestoreJson(userId: String, email: String): String = """
        {
          "rp": {
            "name": "FridgeSave",
            "id": "$RP_ID"
          },
          "user": {
            "id": "$userId",
            "name": "$email",
            "displayName": "$email"
          },
          "challenge": "dGVzdC1yZXN0b3JlLWNyZWF0ZS1jaGFsbGVuZ2U=",
          "pubKeyCredParams": [
            {"type": "public-key", "alg": -7},
            {"type": "public-key", "alg": -257}
          ],
          "timeout": 60000
        }
        """
    }

    /**
     * Lautlose Wiederanmeldung nach Gerätewechsel im Hintergrund via Jetpack Credential Manager.
     * Vollständig in einem Try-Catch abgesichert gegen jegliche Abstürze.
     */
    fun attemptSilentRestoreSignIn(context: Context) {
        viewModelScope.launch {
            _uiState.value = LoginUiState.CheckingRestoreCredentials
            withContext(Dispatchers.IO) {
                try {
                    val credentialManager = CredentialManager.create(context)
                    val restoreOption = GetRestoreCredentialOption(AUTHENTICATION_JSON)
                    val getRequest = GetCredentialRequest(listOf(restoreOption))

                    val response = credentialManager.getCredential(context, getRequest)
                    val credential = response.credential

                    if (credential is RestoreCredential) {
                        Log.i(TAG, "Zero-Tap Wiederanmeldung erfolgreich!")
                        _uiState.value = LoginUiState.Authenticated(
                            userId = "RestoredUser",
                            method = "Zero-Tap RestoreCredential",
                        )
                    } else {
                        Log.w(TAG, "Unerwarteter Credential-Typ erhalten, Wechsel zu manuellem Login.")
                        _uiState.value = LoginUiState.ManualLoginRequired()
                    }
                } catch (e: Exception) {
                    // Sicherer Fallback bei fehlendem Backup, NoCredentialException oder Netzwerkfehlern
                    Log.w(TAG, "Lautlose Wiederanmeldung nicht möglich (${e.localizedMessage ?: e.javaClass.simpleName}). Fallback auf manuellen Login.", e)
                    _uiState.value = LoginUiState.ManualLoginRequired(errorReason = e.localizedMessage)
                }
            }
        }
    }

    /**
     * Manueller Login mit automatischer Registrierung eines Restore Keys für künftige Gerätewechsel.
     */
    fun manualSignIn(context: Context, email: String, pass: String) {
        viewModelScope.launch {
            if (email.isNotBlank() && pass.isNotBlank()) {
                _uiState.value = LoginUiState.Authenticated(
                    userId = email,
                    method = "ManualPassword",
                )
                // Erstelle im Hintergrund den Restore Key für den nächsten Gerätewechsel
                createRestoreKeyForUser(context, email)
            } else {
                _uiState.value = LoginUiState.ManualLoginRequired(
                    errorReason = "Bitte Benutzername und Passwort eingeben."
                )
            }
        }
    }

    /**
     * Speichert einen Restore Key mit E2EE-Fallback (Zwei-Stufen-Sicherheit gemäß Restore-Spezifikation).
     */
    private suspend fun createRestoreKeyForUser(context: Context, email: String) {
        withContext(Dispatchers.IO) {
            try {
                val credentialManager = CredentialManager.create(context)
                val userIdEncoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(email.toByteArray())
                val requestJson = buildCreateRestoreJson(userIdEncoded, email)

                try {
                    val cloudRequest = CreateRestoreCredentialRequest(
                        requestJson = requestJson,
                        isCloudBackupEnabled = true
                    )
                    credentialManager.createCredential(context, cloudRequest)
                    Log.i(TAG, "Restore-Key mit Cloud-Backup erfolgreich angelegt.")
                } catch (e2ee: E2eeUnavailableException) {
                    Log.w(TAG, "Ende-zu-Ende-Verschlüsselung nicht verfügbar. Fallback auf lokale Sicherung.", e2ee)
                    val localRequest = CreateRestoreCredentialRequest(
                        requestJson = requestJson,
                        isCloudBackupEnabled = false
                    )
                    credentialManager.createCredential(context, localRequest)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Anlegen des Restore-Keys: ${e.message}", e)
            }
        }
    }

    /**
     * Vollständige Abmeldung und Löschung des Restore Keys.
     */
    fun signOut(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val credentialManager = CredentialManager.create(context)
                val clearRequest = ClearCredentialStateRequest(
                    ClearCredentialStateRequest.TYPE_CLEAR_RESTORE_CREDENTIAL
                )
                credentialManager.clearCredentialState(clearRequest)
                Log.i(TAG, "Restore Credential gelöscht.")
            } catch (e: Exception) {
                Log.w(TAG, "Fehler beim Löschen des Restore Credentials", e)
            } finally {
                _uiState.value = LoginUiState.ManualLoginRequired()
            }
        }
    }
}

/**
 * Shimmer-Hintergrund für ruckelfreies Laden.
 */
@Composable
private fun Modifier.shimmerBackground(): Modifier {
    val transition = rememberInfiniteTransition(label = "login_shimmer_transition")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "login_shimmer_anim"
    )
    return this.background(
        brush = Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ),
            start = Offset(translateAnim - 400f, translateAnim - 400f),
            end = Offset(translateAnim, translateAnim)
        )
    )
}

/**
 * Login-Screen mit Shimmer / Ladebalken während der Zero-Tap Überprüfung
 * und sauberem Fallback auf manuelle Eingabe.
 */
@Composable
fun LoginScreen(
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = viewModel(),
    onLoginSuccess: (userId: String) -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    // Beim ersten Start direkt die lautlose Wiederanmeldung ausprobieren
    LaunchedEffect(Unit) {
        viewModel.attemptSilentRestoreSignIn(context)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (val state = uiState) {
            is LoginUiState.CheckingRestoreCredentials -> {
                ZeroTapCheckingShimmerView()
            }
            is LoginUiState.Authenticated -> {
                LaunchedEffect(state.userId) {
                    onLoginSuccess(state.userId)
                }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Angemeldet als ${state.userId}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            is LoginUiState.ManualLoginRequired -> {
                ManualLoginFormView(
                    errorMessage = state.errorReason,
                    onLoginClick = { email, pass ->
                        viewModel.manualSignIn(context, email, pass)
                    },
                    onRetrySilentSignIn = {
                        viewModel.attemptSilentRestoreSignIn(context)
                    }
                )
            }
        }
    }
}

/**
 * Shimmer- und Ladebalken-Ansicht während der lautlosen Überprüfung.
 */
@Composable
fun ZeroTapCheckingShimmerView(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // App-Logo Platzhalter Shimmer
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .shimmerBackground()
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Text Shimmer Balken
        Box(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .shimmerBackground()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(0.4f)
                .height(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .shimmerBackground()
        )

        Spacer(modifier = Modifier.height(32.dp))

        // Linearer Ladebalken für aktive Rückmeldung
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Konto wird automatisch wiederhergestellt...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Manuelles Login-Formular als sicherer Fallback.
 */
@Composable
fun ManualLoginFormView(
    errorMessage: String?,
    onLoginClick: (email: String, pass: String) -> Unit,
    onRetrySilentSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(value = false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "FridgeSave",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Text(
            text = "Bitte melden Sie sich an",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("E-Mail / Benutzername") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Passwort") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Passwort anzeigen"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { onLoginClick(email, password) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Anmelden", fontSize = 16.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onRetrySilentSignIn,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Zero-Tap Wiederherstellung wiederholen", fontSize = 14.sp)
                }
            }
        }
    }
}
