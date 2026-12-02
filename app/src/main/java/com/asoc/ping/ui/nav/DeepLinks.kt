package com.asoc.ping.ui.nav

import com.asoc.ping.widget.WidgetTap
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * `ping://incident/<id>`, `ping://signal/<sourceKey>`, `ping://inbox`. Used by notifications; also
 * accepted from other apps (MainActivity is exported). A link only ever opens a screen: it never
 * sends, accepts or changes anything, and malformed links just open the app as usual.
 */
object DeepLinks {
    const val SCHEME = "ping"

    fun incident(id: String) = "$SCHEME://incident/${enc(id)}"
    fun signal(sourceKey: String) = "$SCHEME://signal/${enc(sourceKey)}"
    const val INBOX = "$SCHEME://inbox"

    fun parse(uri: String?): WidgetTap? {
        val u = uri?.trim() ?: return null
        if (!u.startsWith("$SCHEME://")) return null
        val rest = u.removePrefix("$SCHEME://")
        val host = rest.substringBefore('/')
        val arg = rest.substringAfter('/', "").substringBefore('?').let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        return when (host) {
            "inbox" -> WidgetTap.Home()
            "incident" -> WidgetTap.parse(WidgetTap.DEST_INCIDENT, arg)
            "signal" -> WidgetTap.parse(WidgetTap.DEST_REPLY, arg)
            else -> null
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
