package de.citexnode.turnstile

import org.json.JSONObject

/**
 * The page the widget renders on, carried inside the library.
 *
 * Embedding it is what makes this usable without hosting anything: the caller
 * needs a site key and the hostname it belongs to, and nothing else. It is
 * loaded through `loadDataWithBaseURL`, where the base URL supplies the origin
 * Turnstile checks the key against.
 *
 * Kept byte-for-byte equivalent to the Swift package's copy. Two languages
 * cannot share a string literal, so the two are checked against each other by
 * hand whenever either changes — see README.
 */
internal object ChallengePage {

    fun html(siteKey: String, language: String?, theme: String): String {
        val options = listOfNotNull(
            "sitekey: ${json(siteKey)}",
            language?.let { "language: ${json(it)}" },
            "theme: ${json(theme)}",
        ).joinToString(",\n      ")

        return """
<!doctype html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  :root { color-scheme: light dark; }
  html, body { height: 100%; margin: 0; }
  body { display: flex; align-items: center; justify-content: center; background: transparent; }
</style>
</head>
<body>
<div id="w"></div>
<script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit&onload=onloadTurnstileCallback" async defer></script>
<script>
  function send(payload, isError) {
    // Two channels. The JavascriptInterface is the one this library registers;
    // the navigation is what a page hosted elsewhere can use without any
    // registration. Whichever arrives first wins.
    try {
      if (isError) window.TurnstileBridge.onError(payload);
      else window.TurnstileBridge.onToken(payload);
    } catch (e) {}
  }
  function deliver(token) {
    send(token, false);
    try { location.href = "turnstile://token?value=" + encodeURIComponent(token); } catch (e) {}
  }
  function fail(reason) {
    send(reason, true);
    try { location.href = "turnstile://token?error=" + encodeURIComponent(reason); } catch (e) {}
  }
  window.onloadTurnstileCallback = function () {
    window.turnstile.render("#w", {
      $options,
      callback: deliver,
      "error-callback": function () { fail("error"); },
      // A token is single-use and short-lived. Letting it expire in silence
      // hands the caller a string their backend rejects, and the person sees
      // "try again" with nothing visibly wrong.
      "expired-callback": function () { fail("expired"); }
    });
  };
  // No manual call: Turnstile invokes onloadTurnstileCallback itself once it
  // is ready (see &onload= above). Calling it by hand loses a race against the
  // async script and silently renders nothing.
</script>
</body>
</html>
""".trimIndent()
    }

    /**
     * A site key is caller-supplied and lands inside a script. Encoding it as
     * JSON rather than pasting it between quotes is what keeps a stray quote
     * from becoming script in this page. `JSONObject.quote` is in the platform,
     * so this costs no dependency.
     */
    private fun json(value: String): String = JSONObject.quote(value)
}
