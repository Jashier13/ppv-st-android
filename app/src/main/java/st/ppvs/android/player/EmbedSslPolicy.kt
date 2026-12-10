package st.ppvs.android.player

/**
 * SSL error policy for rotating embed hosts (tech-stack doc §7): some embed
 * certs fail verification, and embed domains rotate, so the policy is
 *
 *   proceed for known embed hosts only; fail soft (caller shows retry) otherwise.
 *
 * "Known" = hosts the API itself handed us at load time (the API is the source
 * of truth for embed hosts) plus the small set of hosts observed during
 * research. Everything else is rejected.
 */
class EmbedSslPolicy(knownHosts: Set<String> = emptySet()) {

    private val known: Set<String> =
        (knownHosts + OBSERVED_EMBED_HOSTS).mapTo(mutableSetOf()) { normalize(it) }

    /** True when an SSL error for [host] may be proceeded past. */
    fun shouldProceed(host: String?): Boolean =
        host != null && normalize(host) in known

    /** Hosts this policy will proceed for (for diagnostics/UI). */
    fun knownHosts(): Set<String> = known.toSet()

    companion object {
        /** Embed hosts observed during research (2026-12-09); rotates, so this is only a floor. */
        val OBSERVED_EMBED_HOSTS = setOf("taifood-blog.asia")

        fun normalize(host: String): String =
            host.lowercase().trim().removePrefix("www.").removeSuffix(".")
    }
}