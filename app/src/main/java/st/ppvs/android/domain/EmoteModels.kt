package st.ppvs.android.domain

import kotlinx.serialization.Serializable

/** One entry from the site's `/assets/7tv.json` emote table. */
@Serializable
data class EmoteEntry(
    val id: String = "",
    val name: String = "",
)
