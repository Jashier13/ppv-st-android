package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import st.ppvs.android.data.api.VodApi
import st.ppvs.android.domain.VodCategory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VOD library. Single fetch-and-publish repository: the API has no incremental
 * endpoint, so [refresh] replaces the whole list and [vods] publishes it.
 */
@Singleton
class VodRepository @Inject constructor(
    private val api: VodApi,
) {

    private val _vods = MutableStateFlow<List<VodCategory>>(emptyList())
    val vods: StateFlow<List<VodCategory>> = _vods.asStateFlow()

    suspend fun refresh(): Result<List<VodCategory>> = runCatching {
        val response = api.vods()
        check(response.success) { "API reported success=false" }
        _vods.value = response.vods
        response.vods
    }
}