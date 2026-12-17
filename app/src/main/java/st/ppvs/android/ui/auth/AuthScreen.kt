package st.ppvs.android.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.citexnode.turnstile.Turnstile
import de.citexnode.turnstile.TurnstileCancelled
import de.citexnode.turnstile.TurnstileRefused
import kotlinx.coroutines.launch
import st.ppvs.android.domain.OAuthProvider

/**
 * Cloudflare Turnstile site key — the site's own (runtimeConfig
 * `turnstile.siteKey`, verified in its HTML payload). The key is bound to
 * the ppv.st hostname, so the challenge WebView must claim that origin.
 */
const val TURNSTILE_SITE_KEY = "0x4AAAAAABFfDXK-_Myp6g3C"
const val TURNSTILE_ORIGIN = "https://ppv.st"

/**
 * Auth screen (Phase 7) — the site's `/auth/{login,register,recover,verify}`
 * flows in one composable. Register/recover/verify-email gate their submit
 * behind the Turnstile challenge sheet (vendored `de.citexnode:turnstile`);
 * login does not (the site doesn't either). OAuth buttons open the provider
 * in a Custom Tab; the callback is intercepted app-level (MainActivity).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    mode: AuthMode,
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The challenge sheet is a DialogFragment; MainActivity is a
    // ComponentActivity (a FragmentActivity), so its supportFragmentManager
    // is the host.
    val fragmentManager =
        (androidx.activity.compose.LocalActivity.current as? androidx.fragment.app.FragmentActivity)
            ?.supportFragmentManager
    val scope = rememberCoroutineScope()

    // Mode can change after first composition (deep links); keep in sync.
    androidx.compose.runtime.LaunchedEffect(mode) { viewModel.setMode(mode) }
    androidx.compose.runtime.LaunchedEffect(state.done) {
        if (state.done) onSignedIn()
    }

    /** Run [block] behind the Turnstile sheet; null when dismissed/refused. */
    fun withTurnstile(block: suspend (String) -> Unit) {
        scope.launch {
            val fm = fragmentManager ?: return@launch
            val token = try {
                Turnstile.token(
                    siteKey = TURNSTILE_SITE_KEY,
                    origin = TURNSTILE_ORIGIN,
                    fragments = fm,
                )
            } catch (_: TurnstileCancelled) {
                return@launch
            } catch (e: TurnstileRefused) {
                viewModel.fail("CAPTCHA refused (${e.reason}) — try again")
                return@launch
            }
            block(token)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (state.mode) {
                            AuthMode.LOGIN -> "Sign in"
                            AuthMode.REGISTER -> "Register"
                            AuthMode.RECOVER -> "Recover account"
                            AuthMode.VERIFY -> "Verify email"
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.mode) {
                AuthMode.LOGIN -> {
                    OutlinedTextField(
                        value = state.login,
                        onValueChange = viewModel::onLoginChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Username or email") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.password,
                        onValueChange = viewModel::onPasswordChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password") },
                        singleLine = true,
                    )
                    SubmitButton(
                        label = "Sign in",
                        enabled = state.canLogin,
                        busy = state.busy,
                        onClick = viewModel::login,
                    )
                    TextButton(onClick = { viewModel.setMode(AuthMode.RECOVER) }) {
                        Text("Lost your password? Recover account")
                    }
                    OAuthRow(viewModel)
                }

                AuthMode.REGISTER -> {
                    OutlinedTextField(
                        value = state.username,
                        onValueChange = viewModel::onUsernameChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Username (1–16 alphanumeric chars)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::onEmailChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.password1,
                        onValueChange = viewModel::onPassword1Change,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password (min 8 chars)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.password2,
                        onValueChange = viewModel::onPassword2Change,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Confirm password") },
                        singleLine = true,
                        isError = state.password2.isNotEmpty() && state.password1 != state.password2,
                    )
                    SubmitButton(
                        label = "Register",
                        enabled = state.canRegister,
                        busy = state.busy,
                        onClick = { withTurnstile(viewModel::register) },
                    )
                    TextButton(onClick = { viewModel.setMode(AuthMode.LOGIN) }) {
                        Text("Already have an account? Sign in")
                    }
                    OAuthRow(viewModel)
                }

                AuthMode.RECOVER -> {
                    Text(
                        "We'll send you a link to reset your password.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::onEmailChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email address") },
                        singleLine = true,
                    )
                    SubmitButton(
                        label = "Send reset link",
                        enabled = state.canRecover,
                        busy = state.busy,
                        onClick = { withTurnstile(viewModel::recover) },
                    )
                    // Reset completion (the emailed link carries ?code=).
                    OutlinedTextField(
                        value = state.code,
                        onValueChange = viewModel::onCodeChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Reset code (from the email link)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.password1,
                        onValueChange = viewModel::onPassword1Change,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("New password") },
                        singleLine = true,
                    )
                    SubmitButton(
                        label = "Set new password",
                        enabled = state.canReset,
                        busy = state.busy,
                        onClick = viewModel::recoverReset,
                    )
                }

                AuthMode.VERIFY -> {
                    Text(
                        "Verify the email belongs to you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::onEmailChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email address") },
                        singleLine = true,
                    )
                    SubmitButton(
                        label = "Send verification email",
                        enabled = state.canRecover,
                        busy = state.busy,
                        onClick = { withTurnstile(viewModel::verifyEmail) },
                    )
                    OutlinedTextField(
                        value = state.code,
                        onValueChange = viewModel::onCodeChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Verification code (from the email)") },
                        singleLine = true,
                    )
                    SubmitButton(
                        label = "Verify",
                        enabled = state.canVerifyCode,
                        busy = state.busy,
                        onClick = viewModel::verifyCode,
                    )
                }
            }

            state.message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
            state.error?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SubmitButton(
    label: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.height(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(label)
        }
    }
}

/** Discord + Twitch login — the site's two OAuth providers, with brand icons. */
@Composable
private fun OAuthRow(viewModel: AuthViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = {
                viewModel.startOAuth(OAuthProvider.DISCORD) { url ->
                    runCatching {
                        CustomTabsIntent.Builder().build()
                            .launchUrl(context, url.toUri())
                    }
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                painterResource(st.ppvs.android.R.drawable.ic_discord),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Discord")
        }
        OutlinedButton(
            onClick = {
                viewModel.startOAuth(OAuthProvider.TWITCH) { url ->
                    runCatching {
                        CustomTabsIntent.Builder().build()
                            .launchUrl(context, url.toUri())
                    }
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                painterResource(st.ppvs.android.R.drawable.ic_twitch),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Twitch")
        }
    }
}