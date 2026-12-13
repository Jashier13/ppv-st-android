package st.ppvs.android.ui.auth

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import st.ppvs.android.data.repo.AuthRepository
import st.ppvs.android.domain.AuthUser
import st.ppvs.android.domain.OAuthProvider

/**
 * Auth VM (Phase 7): form gating, success/error surfacing, and the Turnstile
 * token passthrough for the captcha-gated flows.
 */
class AuthViewModelTest {

    private val repo = mockk<AuthRepository>()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = AuthViewModel(repo)

    @Test
    fun `login success marks done`() = runTest {
        coEvery { repo.login("tester", "hunter2hunter2") } returns
            AuthUser(id = 1, username = "tester")
        val vm = viewModel()
        vm.onLoginChange("tester")
        vm.onPasswordChange("hunter2hunter2")
        vm.login()
        assertTrue(vm.uiState.value.done)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `login failure surfaces the server error`() = runTest {
        coEvery { repo.login(any(), any()) } throws IllegalArgumentException("Invalid credentials")
        val vm = viewModel()
        vm.onLoginChange("tester")
        vm.onPasswordChange("hunter2hunter2")
        vm.login()
        assertFalse(vm.uiState.value.done)
        assertEquals("Invalid credentials", vm.uiState.value.error)
    }

    @Test
    fun `login is gated on a valid form`() = runTest {
        val vm = viewModel()
        vm.login() // empty form — no repo call, no state change
        assertFalse(vm.uiState.value.done)
        assertEquals("", vm.uiState.value.login)
    }

    @Test
    fun `register forwards the turnstile token and both passwords`() = runTest {
        coEvery {
            repo.register("tester", "u@example.com", "pw1pw1pw1", "pw1pw1pw1", "ts-token")
        } returns "Account created"
        val vm = viewModel()
        vm.setMode(AuthMode.REGISTER)
        vm.onUsernameChange("tester")
        vm.onEmailChange("u@example.com")
        vm.onPassword1Change("pw1pw1pw1")
        vm.onPassword2Change("pw1pw1pw1")
        vm.register("ts-token")
        assertEquals("Account created", vm.uiState.value.message)
        assertFalse(vm.uiState.value.done)
    }

    @Test
    fun `recover shows the sent-confirmation message`() = runTest {
        coEvery { repo.recover("u@example.com", "ts") } returns Unit
        val vm = viewModel()
        vm.setMode(AuthMode.RECOVER)
        vm.onEmailChange("u@example.com")
        vm.recover("ts")
        assertTrue(vm.uiState.value.message.orEmpty().contains("Reset request sent"))
    }

    @Test
    fun `startOAuth returns the provider url`() = runTest {
        coEvery { repo.authorizeUrl(OAuthProvider.DISCORD) } returns
            "https://discord.com/oauth2/authorize?state=x"
        val vm = viewModel()
        var url: String? = null
        vm.startOAuth(OAuthProvider.DISCORD) { url = it }
        assertEquals("https://discord.com/oauth2/authorize?state=x", url)
    }
}