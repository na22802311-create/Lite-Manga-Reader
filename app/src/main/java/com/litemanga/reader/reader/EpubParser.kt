package com.litemanga.reader.reader

import com.litemanga.reader.models.MangaFormat
import com.litemanga.reader.utils.NaturalOrder
import java.net.URLDecoder

/** Reading order of the images in an EPUB: follows the spine, falls back to natural file order. */
object EpubParser {
    private val ITEM = Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ITEMREF = Regex("<itemref\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val REF = Regex("(?:src|href)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    private fun attr(tag: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)

    fun resolvePath(baseDir: String, rel: String): String {
        val parts = ArrayList<String>()
        if (!rel.startsWith("/") && baseDir.isNotEmpty()) parts.addAll(baseDir.split('/'))
        for (seg in rel.substringBefore('#').substringBefore('?').split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    private fun decode(s: String) = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)

    fun pageOrder(names: Collection<String>, read: (String) -> String?): List<String> {
        val nameSet = names.toHashSet()
        val fallback = names.filter { MangaFormat.isImage(it) }.sortedWith(NaturalOrder)
        val container = read("META-INF/container.xml") ?: return fallback
        val opfPath = Regex("full-path\\s*=\\s*[\"']([^\"']+)[\"']").find(container)?.groupValues?.get(1)
            ?: return fallback
        val opf = read(opfPath) ?: return fallback
        val opfDir = opfPath.substringBeforeLast('/', "")

        val manifest = HashMap<String, String>()
        for (m in ITEM.findAll(opf)) {
            val id = attr(m.value, "id") ?: continue
            val href = attr(m.value, "href") ?: continue
            manifest[id] = href
        }

        val result = LinkedHashSet<String>()
        for (r in ITEMREF.findAll(opf)) {
            val href = manifest[attr(r.value, "idref") ?: continue] ?: continue
            val docPath = resolvePath(opfDir, decode(href))
            val html = read(docPath) ?: continue
            val docDir = docPath.substringBeforeLast('/', "")
            for (ref in REF.findAll(html)) {
                val p = resolvePath(docDir, decode(ref.groupValues[1]))
                if (p in nameSet && MangaFormat.isImage(p)) result.add(p)
            }
        }
        return if (result.isEmpty()) fallback else result.toList()
    }
}
