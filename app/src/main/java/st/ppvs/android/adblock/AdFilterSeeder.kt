package st.ppvs.android.adblock

import android.content.Context

/**
 * Seeds the Edsuns engine on app start (Phase 4):
 *
 * 1. Hosted subscriptions — AdGuard Base (which bundles EasyList) and
 *    standalone EasyList — added once per install (`hasInstallation` gate),
 *    then downloaded via the library's WorkManager pipeline.
 * 2. The bundled ppv.st custom list (`assets/filters/ppv-st.txt`) — pattern
 *    rules for the rotating embed/ad hosts. Appended to the engine's custom
 *    filter on every launch; idempotent via `CustomFilter.contains`.
 *
 * The custom filter is also where "report an ad" rules land
 * ([EdsunsAdFilterEngine.reportAd]), so user-reported rules and the bundled
 * list coexist in one rule set.
 */
object AdFilterSeeder {

    /** AdGuard Base filter — "EasyList + AdGuard English filter" (verified header). */
    const val ADGUARD_BASE_URL = "https://filters.adtidy.org/extension/chromium/filters/2.txt"

    /** EasyList proper (canonical upstream). */
    const val EASYLIST_URL = "https://easylist.to/easylist/easylist.txt"

    /** Bundled ppv.st custom list, shipped in assets. */
    const val BUNDLED_LIST_ASSET = "filters/ppv-st.txt"

    fun seed(context: Context, engine: EdsunsAdFilterEngine) {
        subscribeHostedLists(engine)
        seedBundledCustomList(context, engine)
    }

    /** Add + download the hosted subscriptions; no-op after the first install. */
    fun subscribeHostedLists(engine: EdsunsAdFilterEngine) {
        val adFilter = engine.adFilter
        if (adFilter.hasInstallation) return
        val viewModel = adFilter.viewModel
        viewModel.addFilter("AdGuard Base", ADGUARD_BASE_URL)
        viewModel.addFilter("EasyList", EASYLIST_URL)
        viewModel.filters.value.orEmpty().values.forEach { viewModel.download(it.id) }
    }

    /** Append the bundled ppv.st rules to the custom filter (idempotent). */
    fun seedBundledCustomList(context: Context, engine: EdsunsAdFilterEngine) {
        val rules = runCatching {
            context.assets.open(BUNDLED_LIST_ASSET).bufferedReader().use { it.readLines() }
        }.getOrDefault(emptyList())
        engine.addCustomRules(rules)
    }
}