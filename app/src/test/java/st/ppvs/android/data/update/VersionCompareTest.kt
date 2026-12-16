package st.ppvs.android.data.update

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * GitHub-tag vs installed-versionName comparator: strips the "v" prefix,
 * compares numerically component-wise, pads missing components, and falls back
 * to lexical compare for non-numeric parts.
 */
class VersionCompareTest {

    @Test
    fun `newer patch version is greater`() {
        assertTrue(VersionCompare.compare("1.0.1", "1.0.0") > 0)
    }

    @Test
    fun `leading v prefix is ignored`() {
        assertTrue(VersionCompare.compare("v1.2.0", "1.1.9") > 0)
        assertEquals(0, VersionCompare.compare("v1.0.0", "1.0.0"))
    }

    @Test
    fun `equal versions compare zero`() {
        assertEquals(0, VersionCompare.compare("1.0.0", "1.0.0"))
        assertEquals(0, VersionCompare.compare("v2.3.4", "2.3.4"))
    }

    @Test
    fun `older version is less`() {
        assertTrue(VersionCompare.compare("1.0.0", "1.0.1") < 0)
        assertTrue(VersionCompare.compare("0.9.9", "1.0.0") < 0)
    }

    @Test
    fun `missing components pad with zero`() {
        // 1.1 == 1.1.0, which is greater than 1.0.9
        assertTrue(VersionCompare.compare("1.1", "1.0.9") > 0)
        assertEquals(0, VersionCompare.compare("1.1", "1.1.0"))
    }

    @Test
    fun `non-numeric suffix falls back to lexical compare`() {
        assertTrue(VersionCompare.compare("1.0.1-beta", "1.0.0") > 0)
    }
}