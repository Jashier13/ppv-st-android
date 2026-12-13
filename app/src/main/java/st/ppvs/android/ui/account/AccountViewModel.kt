package st.ppvs.android.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import st.ppvs.android.data.repo.AuthRepository
import st.ppvs.android.domain.AuthUser
import javax.inject.Inject

/**
 * Account screen state (Phase 7): the logged-in user record plus a
 * session-refresh action. Logout is fire-and-forget through the repository
 * (server invalidation is best-effort; local state always clears).
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    val user: StateFlow<AuthUser?> = authRepository.user
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.user.value)

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            authRepository.logout()
            onDone()
        }
    }

    fun refresh() {
        viewModelScope.launch { authRepository.refreshState() }
    }
}