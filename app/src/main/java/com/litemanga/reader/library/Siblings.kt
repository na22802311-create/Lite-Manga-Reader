package com.litemanga.reader.library

const val EXT_AUTH = "com.android.externalstorage.documents"

/**
 * Document id the external-storage provider would use for a plain file path, e.g.
 * "/storage/emulated/0/MH/x/Chapter 01.cbz" -> "primary:MH/x/Chapter 01.cbz". Null when the path is not on shared storage.
 */
fun docIdFromPath(path: String): String? {
    Regex("(?:^|/)storage/emulated/0/(.+)$").find(path)?.let { return "primary:" + it.groupValues[1] }
    Regex("^/sdcard/(.+)$").find(path)?.let { return "primary:" + it.groupValues[1] }
    Regex("(?:^|/)storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})/(.+)$").find(path)?.let { return it.groupValues[1] + ":" + it.groupValues[2] }
    return null
}
