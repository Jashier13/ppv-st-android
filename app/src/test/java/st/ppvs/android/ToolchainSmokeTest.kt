package st.ppvs.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Smoke test: verifies the JUnit 5 toolchain is wired up. Replaced by real tests in later phases. */
class ToolchainSmokeTest {

    @Test
    fun `junit5 runs`() {
        assertEquals(4, 2 + 2)
    }
}