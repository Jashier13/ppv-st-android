package st.ppvs.android.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hand-off between the activity (notification taps land as intent extras,
 * including on `singleTop` re-delivery via `onNewIntent`) and the nav host
 * (which owns the NavController). [PpvsNavHost] observes [streamId],
 * navigates to the player route and calls [consume].
 */
object PendingStreamNavigation {

    private val _streamId = MutableStateFlow<Long?>(null)
    val streamId: StateFlow<Long?> = _streamId.asStateFlow()

    fun request(streamId: Long) {
        _streamId.value = streamId
    }

    fun consume() {
        _streamId.value = null
    }
}