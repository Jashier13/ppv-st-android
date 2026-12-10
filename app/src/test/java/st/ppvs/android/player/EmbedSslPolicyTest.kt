package st.ppvs.android.player

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * SSL policy for rotating embed hosts: proceed for known embed hosts only,
 * fail soft otherwise.
 */
class EmbedSslPolicyTest {

    @Test
    fun `observed research embed host proceeds`() {
        val policy = EmbedSslPolicy()
        assertTrue(policy.shouldProceed("taifood-blog.asia"))
    }

    @Test
    fun `api-provided hosts are known and proceed`() {
        val policy = EmbedSslPolicy(knownHosts = setOf("embed.rotating.example"))
        assertTrue(policy.shouldProceed("embed.rotating.example"))
        // The observed-host floor still applies alongside.
        assertTrue(policy.shouldProceed("taifood-blog.asia"))
    }

    @Test
    fun `unknown hosts are rejected`() {
        val policy = EmbedSslPolicy(knownHosts = setOf("embed.rotating.example"))
        assertFalse(policy.shouldProceed("evil.example"))
        assertFalse(policy.shouldProceed(null))
    }

    @Test
    fun `host matching is case-insensitive and trims www and trailing dot`() {
        val policy = EmbedSslPolicy(knownHosts = setOf("Embed.Rotating.Example"))
        assertTrue(policy.shouldProceed("embed.rotating.example"))
        assertTrue(policy.shouldProceed("WWW.embed.rotating.example"))
        assertTrue(policy.shouldProceed("embed.rotating.example."))
        assertTrue(policy.shouldProceed("  EMBED.ROTATING.EXAMPLE  "))
    }

    @Test
    fun `subdomains of a known host are not auto-known`() {
        val policy = EmbedSslPolicy(knownHosts = setOf("embed.example"))
        assertFalse(policy.shouldProceed("cdn.embed.example"))
        assertTrue(policy.shouldProceed("embed.example"))
    }
}