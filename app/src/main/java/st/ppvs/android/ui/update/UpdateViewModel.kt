package st.ppvs.android.ui.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import st.ppvs.android.data.update.ApkInstaller
import st.ppvs.android.data.update.UpdateCheck
import st.ppvs.android.data.update.UpdateInfo
import st.ppvs.android.data.update.UpdateRepository
import javax.inject.Inject

/**
 * Drives the GitHub-release update flow: [check] detects a newer release,
 * [install] downloads its APK and fires the system installer. Shared by the
 * About screen's manual control and the startup [UpdatePrompt].
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val installer: ApkInstaller,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val info: UpdateInfo) : State
        data class Downloading(val progress: Float) : State
        data object Installing : State
        data class Error(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Ask GitHub for the latest release and compare against the installed one. */
    fun check() {
        _state.value = State.Checking
        viewModelScope.launch {
            _state.value = when (val result = repository.check()) {
                UpdateCheck.UpToDate -> State.UpToDate
                is UpdateCheck.Available -> State.Available(result.info)
                UpdateCheck.NoApkAsset -> State.Error("Latest release has no APK asset")
                is UpdateCheck.Error -> State.Error(result.message)
            }
        }
    }

    /** Download the available APK, then hand it to the system installer. */
    fun install() {
        val info = (_state.value as? State.Available)?.info ?: return
        viewModelScope.launch {
            _state.value = State.Downloading(0f)
            runCatching {
                val file = installer.download(info.downloadUrl) { progress ->
                    _state.value = State.Downloading(progress)
                }
                _state.value = State.Installing
                installer.install(file)
            }.onFailure { _state.value = State.Error(it.message ?: "Install failed") }
        }
    }
}