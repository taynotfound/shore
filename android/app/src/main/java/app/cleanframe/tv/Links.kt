package app.cleanframe.tv

import android.net.Uri

/**
 * Open on the TV: a link sent from the phone companion opens in the app it belongs to. YouTube, Netflix, Twitch,
 * Spotify and a few more go to their TV apps; anything else to whatever handles web links, usually a browser.
 * Kids mode and the parental lock apply as they do on Home.
 */
object Links {
    /** Host (without www. or m.) to the TV packages that open it, first installed one wins. */
    private val APPS = listOf(
        listOf("youtube.com", "youtu.be", "music.youtube.com") to listOf("com.google.android.youtube.tv", "com.google.android.youtube.googletv", "com.google.android.youtube"),
        listOf("netflix.com") to listOf("com.netflix.ninja", "com.netflix.mediaclient"),
        listOf("twitch.tv") to listOf("tv.twitch.android.app", "tv.twitch.android.viewer"),
        listOf("open.spotify.com", "spotify.com") to listOf("com.spotify.tv.android", "com.spotify.music"),
        listOf("disneyplus.com") to listOf("com.disney.disneyplus"),
        listOf("primevideo.com") to listOf("com.amazon.amazonvideo.livingroom"),
        listOf("tv.apple.com") to listOf("com.apple.atve.androidtv.appletv"),
        listOf("max.com", "play.max.com") to listOf("com.wbd.stream"),
        listOf("plex.tv", "app.plex.tv", "watch.plex.tv") to listOf("com.plexapp.android"),
        listOf("vimeo.com") to listOf("com.vimeo.android.videoapp"),
        listOf("dailymotion.com") to listOf("com.dailymotion.dailymotion"))

    /** YouTube's short and Shorts links become the watch link its TV app understands. */
    fun normalise(url: String): String {
        val u = Uri.parse(url); val host = host(u)
        val t = u.getQueryParameter("t")?.let { "&t=$it" }.orEmpty()
        if (host == "youtu.be") u.pathSegments.firstOrNull()?.let { return "https://www.youtube.com/watch?v=$it$t" }
        if (host == "youtube.com" && u.pathSegments.size >= 2 && u.pathSegments[0] in setOf("shorts", "live"))
            return "https://www.youtube.com/watch?v=${u.pathSegments[1]}$t"
        return url
    }

    private fun host(u: Uri) = u.host.orEmpty().lowercase().removePrefix("www.").removePrefix("m.")

    /** "ok", "none" (no app opens it), "kids" (not allowed in Kids mode) or "pin" (waiting for the PIN on the TV). */
    fun open(s: Shore, raw: String): String {
        val url = normalise(raw); val host = host(Uri.parse(url))
        val pkgs = APPS.firstOrNull { (hosts, _) -> hosts.any { host == it || host.endsWith(".$it") } }?.second.orEmpty()
        val app = pkgs.firstNotNullOfOrNull { p -> s.installed.firstOrNull { it.pkg == p } }
        if (app != null) {
            if (!Kids.allowed(s, app.id)) { s.error = T("Not in Kids mode"); return "kids" }
            if (app.id in s.lock.apps && s.lock.pin.isNotEmpty() && s.unlockedApp != app.id) {
                s.push(PinScreen(s.nameOf(app)) { s.unlockedApp = app.id; if (!s.bridge.openLink(url, app.pkg)) s.launch(app.id) }); return "pin"
            }
            if (s.bridge.openLink(url, app.pkg)) return "ok"
        }
        // No TV app for this site: a browser, if there is one. Kids mode never opens one.
        if (s.kids) { s.error = T("Not in Kids mode"); return "kids" }
        return if (s.bridge.openView(url)) "ok" else "none"
    }
}
