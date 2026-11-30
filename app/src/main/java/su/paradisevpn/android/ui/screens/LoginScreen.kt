@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package su.paradisevpn.android.ui.screens
import androidx.compose.foundation.layout.heightIn
import su.paradisevpn.android.ui.icons.AppIcons

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import su.paradisevpn.android.ui.components.ParadiseLogoMark
import su.paradisevpn.android.ui.theme.ParadiseWordmark
import su.paradisevpn.android.ui.theme.ParadisePageInset
import androidx.compose.foundation.layout.imePadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import su.paradisevpn.android.ui.components.ParadiseButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import su.paradisevpn.android.ui.components.ParadiseTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import su.paradisevpn.android.data.DeepLinkPollResult
import su.paradisevpn.android.data.ParadiseSessionController
import su.paradisevpn.android.ui.components.paradiseToggle
import su.paradisevpn.android.ui.i18n.tr

private enum class AuthMode { LOGIN, REGISTER }

@Composable
fun LoginScreen(
    session: ParadiseSessionController,
    modifier: Modifier = Modifier,
) {
    val state = session.state
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(AuthMode.LOGIN) }
    var firstName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var acceptedLegal by rememberSaveable { mutableStateOf(false) }
    var attemptedSubmit by rememberSaveable { mutableStateOf(false) }
    var showForgotPassword by rememberSaveable { mutableStateOf(false) }
    var forgotPasswordEmail by rememberSaveable { mutableStateOf("") }

    val normalizedEmail = email.trim()
    val emailValid = normalizedEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
    val passwordValid = password.length >= 8
    val passwordsMatch = password == confirmPassword
    val formError = when {
        !attemptedSubmit -> null
        normalizedEmail.isBlank() -> tr("Введите email", "Enter your email")
        !emailValid -> tr("Введите корректный email", "Enter a valid email")
        mode == AuthMode.REGISTER && !passwordValid -> tr("Пароль должен содержать минимум 8 символов", "Password must contain at least 8 characters")
        mode == AuthMode.REGISTER && !passwordsMatch -> tr("Пароли не совпадают", "Passwords do not match")
        mode == AuthMode.REGISTER && state.legalConsent?.required == true && !acceptedLegal -> tr("Примите условия использования и политику конфиденциальности", "Accept the terms and privacy policy")
        else -> null
    }

    LaunchedEffect(Unit) { session.loadLegalConsent() }
    LaunchedEffect(state.legalConsent?.prechecked) {
        if (state.legalConsent?.prechecked == true) acceptedLegal = true
    }

    val registeredEmail = state.registrationPendingEmail
    if (registeredEmail != null) {
        RegistrationSentScreen(
            email = registeredEmail,
            onBackToLogin = {
                email = registeredEmail
                password = ""
                confirmPassword = ""
                mode = AuthMode.LOGIN
                session.clearRegistrationPending()
            },
            modifier = modifier,
        )
        return
    }

    fun login() {
        attemptedSubmit = true
        if (!emailValid || password.isBlank() || state.loginLoading) return
        scope.launch { session.loginEmail(normalizedEmail, password) }
    }

    fun register() {
        attemptedSubmit = true
        if (formError != null || state.registrationLoading) return
        scope.launch {
            val success = session.registerEmail(
                firstName = firstName,
                email = email,
                password = password,
                confirmPassword = confirmPassword,
                acceptedLegal = acceptedLegal,
            )
            if (success && session.state.registrationPendingEmail == null) {
                password = ""
                confirmPassword = ""
                mode = AuthMode.LOGIN
            }
        }
    }

    BackHandler(enabled = mode == AuthMode.REGISTER) { mode = AuthMode.LOGIN }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ParadisePageInset, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ParadiseLogoMark(modifier = Modifier.size(76.dp))
            Text(
                text = "Paradise VPN",
                style = MaterialTheme.typography.displayMedium,
                fontFamily = ParadiseWordmark,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = tr("Твой райский уголок интернета", "Your little corner of internet paradise"),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = ParadiseShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AuthMode.entries.forEach { tab ->
                        val isSelected = tab == mode
                        val label = when (tab) {
                            AuthMode.LOGIN -> tr("Вход", "Sign in")
                            AuthMode.REGISTER -> tr("Регистрация", "Register")
                        }
                        Button(
                            onClick = { mode = tab },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics { selected = isSelected },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.background
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = null,
                        ) {
                            Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ParadiseShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(Modifier.padding(18.dp)) {
                    AnimatedVisibility(visible = mode == AuthMode.REGISTER) {
                        Column {
                            OutlinedTextField(
                                value = firstName,
                                onValueChange = { firstName = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = ParadiseShape,
                                label = { Text(tr("Имя", "Name")) },
                                leadingIcon = { Icon(AppIcons.Person, null) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = attemptedSubmit && !emailValid,
                        supportingText = if (attemptedSubmit && !emailValid) {
                            { Text(if (normalizedEmail.isBlank()) tr("Введите email", "Enter your email") else tr("Пример: name@example.com", "Example: name@example.com")) }
                        } else null,
                        shape = ParadiseShape,
                        label = { Text("Email") },
                        leadingIcon = { Icon(AppIcons.Email, null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = ParadiseShape,
                        label = { Text(tr("Пароль", "Password")) },
                        leadingIcon = { Icon(AppIcons.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                    contentDescription = if (showPassword) tr("Скрыть пароль", "Hide password") else tr("Показать пароль", "Show password"),
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (mode == AuthMode.LOGIN) ImeAction.Done else ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (mode == AuthMode.LOGIN) login() }),
                    )
                    if (mode == AuthMode.LOGIN && attemptedSubmit && password.isBlank()) {
                        Text(
                            tr("Введите пароль", "Enter your password"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                        )
                    }

                    if (mode == AuthMode.LOGIN) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            androidx.compose.material3.TextButton(
                                onClick = { showForgotPassword = true },
                            ) {
                                Text(
                                    tr("Забыли пароль?", "Forgot password?"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = mode == AuthMode.REGISTER) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = ParadiseShape,
                                label = { Text(tr("Повторите пароль", "Confirm password")) },
                                leadingIcon = { Icon(AppIcons.Lock, null) },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { register() }),
                                isError = attemptedSubmit && (!passwordValid || !passwordsMatch),
                                supportingText = if (attemptedSubmit && !passwordValid) {
                                    { Text(tr("Минимум 8 символов", "At least 8 characters")) }
                                } else if (attemptedSubmit && !passwordsMatch) {
                                    { Text(tr("Пароли должны совпадать", "Passwords must match")) }
                                } else null,
                            )

                            if (state.legalConsent?.required == true) {
                                Spacer(Modifier.height(10.dp))
                                val legalLabel = tr(
                                    "Я принимаю правила, оферту и политику конфиденциальности Paradise",
                                    "I accept Paradise terms, offer and privacy policy",
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .paradiseToggle(
                                            label = legalLabel,
                                            checked = acceptedLegal,
                                            onCheckedChange = { acceptedLegal = it },
                                            semanticRole = Role.Checkbox,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = acceptedLegal,
                                        onCheckedChange = null,
                                        modifier = Modifier.clearAndSetSemantics { },
                                    )
                                    Text(
                                        legalLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (attemptedSubmit && !acceptedLegal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    formError?.let { error ->
                        Text(
                            error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { if (mode == AuthMode.LOGIN) login() else register() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                        enabled = !(state.loginLoading || state.registrationLoading),
                    ) {
                        val loading = if (mode == AuthMode.LOGIN) state.loginLoading else state.registrationLoading
                        AnimatedContent(loading, label = "authButton") { isLoading ->
                            if (isLoading) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp)
                                    Text(if (mode == AuthMode.LOGIN) tr("Входим…", "Signing in…") else tr("Создаём аккаунт…", "Creating account…"))
                                }
                            } else {
                                Text(if (mode == AuthMode.LOGIN) tr("Войти", "Sign in") else tr("Зарегистрироваться", "Create account"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Column {
                AnimatedVisibility(visible = mode == AuthMode.LOGIN) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = {
                            if (state.loginLoading) return@FilledTonalButton
                            scope.launch {
                                val deepLink = session.requestTelegramLogin() ?: return@launch
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(deepLink.url)))
                                } catch (_: Exception) {
                                    session.cancelLogin(tr("Не удалось открыть Telegram", "Could not open Telegram"))
                                    return@launch
                                }

                                val deadline = System.currentTimeMillis() + deepLink.expiresIn * 1000L
                                while (isActive && System.currentTimeMillis() < deadline && !session.state.authenticated) {
                                    delay(2_500)
                                    when (runCatching { session.pollTelegramLogin(deepLink.token) }.getOrNull()) {
                                        DeepLinkPollResult.Expired -> return@launch
                                        is DeepLinkPollResult.Success -> return@launch
                                        // Pending, or a transient poll failure (e.g. network
                                        // briefly unavailable while backgrounded for Telegram) —
                                        // keep waiting until the deep link itself expires.
                                        else -> Unit
                                    }
                                }
                                if (!session.state.authenticated) {
                                    session.cancelLogin(tr("Время подтверждения входа истекло", "Sign-in confirmation timed out"))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                        enabled = !state.loginLoading,
                    ) {
                        Icon(AppIcons.Send, contentDescription = null)
                        Text("  " + tr("Войти через Telegram", "Sign in with Telegram"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            }

            AnimatedVisibility(
                visible = state.message != null && !state.authenticated,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                Text(
                    state.message.orEmpty(),
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }

            AnimatedVisibility(
                visible = state.error != null && !state.authenticated,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                Text(
                    state.error.orEmpty(),
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    if (showForgotPassword) {
        ModalBottomSheet(
            onDismissRequest = {
                showForgotPassword = false
                forgotPasswordEmail = ""
                session.clearPasswordReset()
            },
            shape = ParadiseShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                if (state.forgotPasswordSent) {
                    Surface(
                        shape = ParadiseShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Icon(
                            AppIcons.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.padding(20.dp).size(48.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        tr("Письмо отправлено", "Email sent"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr(
                            "Откройте письмо на $forgotPasswordEmail и перейдите по ссылке для сброса пароля.",
                            "Open the email at $forgotPasswordEmail and follow the link to reset your password.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        tr(
                            "После смены пароля вернитесь в приложение и войдите заново.",
                            "After changing your password, return to the app and sign in again.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            showForgotPassword = false
                            forgotPasswordEmail = ""
                            session.clearPasswordReset()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                    ) {
                        Text(tr("Понятно", "Got it"), fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        tr("Сброс пароля", "Reset password"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr(
                            "Мы отправим письмо со ссылкой для смены пароля.",
                            "We will send an email with a link to change your password.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = forgotPasswordEmail,
                        onValueChange = { forgotPasswordEmail = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = ParadiseShape,
                        label = { Text("Email") },
                        leadingIcon = { Icon(AppIcons.Email, null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (forgotPasswordEmail.isNotBlank() && !state.forgotPasswordLoading) {
                                scope.launch { session.requestPasswordReset(forgotPasswordEmail) }
                            }
                        }),
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            scope.launch { session.requestPasswordReset(forgotPasswordEmail) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = ParadiseShape,
                        enabled = forgotPasswordEmail.isNotBlank() && !state.forgotPasswordLoading,
                    ) {
                        if (state.forgotPasswordLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                tr("Отправить ссылку", "Send reset link"),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RegistrationSentScreen(
    email: String,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(shape = ParadiseShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(AppIcons.CheckCircle, contentDescription = null, modifier = Modifier.padding(26.dp).size(54.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(tr("Проверьте почту", "Check your email"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                tr(
                    "Мы отправили письмо на $email. Подтвердите адрес, затем вернитесь и войдите в аккаунт.",
                    "We sent a message to $email. Verify the address, then come back and sign in.",
                ),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            Button(onClick = onBackToLogin, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = ParadiseShape) {
                Text(tr("Вернуться ко входу", "Back to sign in"), fontWeight = FontWeight.Bold)
            }
        }
    }
}
