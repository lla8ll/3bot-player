package dev.bot3.player.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.bot3.player.data.SessionRepository
import dev.bot3.player.ui.theme.Bot3Colors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LoginUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val loggedIn: Boolean = false
)

class LoginViewModel(
    private val sessionRepository: SessionRepository
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (sessionRepository.restoreStoredSession()) {
                _state.value = LoginUiState(loggedIn = true)
            }
        }
    }

    fun login(server: String, username: String, password: String) {
        if (server.isBlank() || username.isBlank() || password.isBlank()) {
            _state.value = LoginUiState(error = "فضلًا املأ الحقول الثلاثة")
            return
        }
        _state.value = LoginUiState(loading = true)
        viewModelScope.launch {
            sessionRepository.login(server, username, password)
                .onSuccess {
                    _state.value = LoginUiState(loggedIn = true)
                }
                .onFailure { e ->
                    _state.value = LoginUiState(
                        error = "تعذّر تسجيل الدخول: ${e.message ?: "خطأ غير معروف"}"
                    )
                }
        }
    }
}

/**
 * Xtream Codes login. The owner enters his own subscription server /
 * username / password here, on the TV. Credentials are stored on-device,
 * encrypted with an Android Keystore key (see CredentialsStore).
 */
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoggedIn: () -> Unit
) {
    val state by viewModel.state.collectAsState()

    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val firstFieldFocus = remember { FocusRequester() }

    LaunchedEffect(state.loggedIn) {
        if (state.loggedIn) onLoggedIn()
    }
    LaunchedEffect(Unit) { firstFieldFocus.requestFocus() }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Bot3Colors.TextPrimary,
        focusedBorderColor = Bot3Colors.Cyan,
        unfocusedBorderColor = Bot3Colors.TextSecondary,
        focusedLabelColor = Bot3Colors.Cyan,
        unfocusedLabelColor = Bot3Colors.TextSecondary,
        cursorColor = Bot3Colors.Cyan
    )

    Box(
        modifier = Modifier.fillMaxSize().background(Bot3Colors.Backdrop),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.width(480.dp).background(Bot3Colors.NavyCard, RoundedCornerShape(24.dp)).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "3bot   /   PLAYER",
                style = MaterialTheme.typography.headlineLarge,
                color = Bot3Colors.Cyan
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "أدخل بيانات اشتراك Xtream لفتح مكتبتك",
                style = MaterialTheme.typography.bodyLarge,
                color = Bot3Colors.TextSecondary
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = server,
                onValueChange = { server = it },
                label = { M3Text("عنوان السيرفر (مثال: example.com:8080)") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().focusRequester(firstFieldFocus)
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { M3Text("اسم المستخدم") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { M3Text("كلمة المرور") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Bot3Colors.Magenta
                )
            }

            Spacer(Modifier.height(18.dp))
            Surface(
                onClick = { if (!state.loading) viewModel.login(server, username, password) },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(28.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Bot3Colors.Blue,
                    focusedContainerColor = Bot3Colors.Cyan,
                    contentColor = Color.White,
                    focusedContentColor = Bot3Colors.Navy
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.loading) "جارٍ الاتصال…" else "تسجيل الدخول",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "تُحفظ بياناتك مشفّرة على هذا الجهاز فقط، ولا تُرسل لأي جهة سوى سيرفر اشتراكك.",
                style = MaterialTheme.typography.bodySmall,
                color = Bot3Colors.TextSecondary
            )
        }
    }
}
