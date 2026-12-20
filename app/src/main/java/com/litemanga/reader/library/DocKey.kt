package com.litemanga.reader.library

import java.net.URLDecoder

private val DOC = Regex("^content://([^/]+)/(?:tree/[^/]+/)?document/([^/?#]+)")

/**
 * Identity of a file independent of how it was reached. The same file picked through different folder
 * grants (or a parent folder) gets a different URI string but the same authority + document id.
 */
fun docKey(uri: String): String {
    val m = DOC.find(uri) ?: return uri
    val id = runCatching { URLDecoder.decode(m.groupValues[2], "UTF-8") }.getOrDefault(m.groupValues[2])
    return m.groupValues[1] + "|" + id
}
