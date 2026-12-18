package st.ppvs.android.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Quality-option extraction: distinct positive video heights, descending;
 * audio and zero-height formats ignored.
 *
 * Built from real media3 objects: [TrackGroup.type] is derived from the
 * first format's container MIME type, and [Tracks.Group.length] is a field
 * backed by the support array — so mocks can't stub them, real objects can.
 */
class VideoHeightsTest {

    // NB: plain-JVM unit tests stub android.text.TextUtils.isEmpty to return
    // false, so TrackGroup's constructor reads sampleMimeType (not container).
    // Set both so the derived track type is correct regardless of the stub.
    private fun format(height: Int, mime: String) =
        Format.Builder()
            .setHeight(height)
            .setSampleMimeType(mime)
            .setContainerMimeType(mime)
            .build()

    private fun group(container: String, vararg heights: Int): Tracks.Group {
        val trackGroup = TrackGroup(*heights.map { format(it, container) }.toTypedArray())
        return Tracks.Group(
            trackGroup,
            /* adaptiveSupported = */ false,
            IntArray(heights.size),
            BooleanArray(heights.size),
        )
    }

    private fun tracks(vararg groups: Tracks.Group) = Tracks(groups.toList())

    @Test
    fun `collects distinct video heights descending`() {
        val result = videoHeights(
            tracks(
                group("video/mp4", 720, 1080, 720, 480),
                group("audio/mp4", 0),
            ),
        )
        assertEquals(listOf(1080, 720, 480), result)
    }

    @Test
    fun `ignores zero-height and audio-only tracks`() {
        assertEquals(emptyList<Int>(), videoHeights(tracks(group("video/mp4", 0))))
        assertEquals(emptyList<Int>(), videoHeights(tracks(group("audio/mp4", 0))))
        assertEquals(emptyList<Int>(), videoHeights(tracks()))
    }

    @Test
    fun `video mime maps to the video track type`() {
        // Sanity: the fixture's mime really is TRACK_TYPE_VIDEO.
        assertEquals(C.TRACK_TYPE_VIDEO, TrackGroup(format(1, "video/mp4")).type)
    }
}