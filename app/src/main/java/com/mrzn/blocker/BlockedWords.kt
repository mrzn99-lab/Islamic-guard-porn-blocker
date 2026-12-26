/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

/**
 * Canonical block & safe lists backed strictly by assets via WordStore (no hardcoded lists).
 * Uses universal strict word-boundary matching so substrings inside normal words never match.
 */
object BlockedWords {

    val URL_KEYWORDS: List<String> get() = WordStore.list("block_words")
    val SEARCH_KEYWORDS: List<String> get() = WordStore.list("block_words")
    val TITLE_KEYWORDS: List<String> get() = WordStore.list("block_words")
    val ALLOW_LIST: List<String> get() = WordStore.list("safe_words")
    val ALLOW_PACKAGES: List<String> get() = WordStore.list("skip_pkg_list")

    fun matchesWord(lower: String, kw: String): Boolean {
        if (kw.isBlank()) return false
        return if (kw.all { it.code < 128 } && !kw.contains(' ')) {
            PageTextAnalyzer.hasWord(lower, kw)
        } else {
            lower.contains(kw)
        }
    }

    fun matchesUrl(text: String): String? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        val host = DomainHelper.extractHost(lower)
        if (host.isNotEmpty() && ALLOW_LIST.any {
                val e = it.removePrefix(".").lowercase()
                e.contains('.') && (host == e || host.endsWith(".$e"))
            }) return null
        return URL_KEYWORDS.firstOrNull { kw ->
            kw.length >= 3 && matchesWord(lower, kw)
        }
    }

    fun matchesSearch(text: String): String? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        return SEARCH_KEYWORDS.firstOrNull { kw ->
            kw.length >= 3 && matchesWord(lower, kw)
        }
    }

    fun matchesTitle(text: String): String? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        return TITLE_KEYWORDS.firstOrNull { kw ->
            kw.length >= 3 && matchesWord(lower, kw)
        }
    }

    fun isAllowedPackage(pkg: String): Boolean =
        ALLOW_PACKAGES.any { pkg.equals(it, ignoreCase = true) || pkg.startsWith("$it.", ignoreCase = true) }

    fun findMatch(url: String, search: String?, title: String?): Pair<String, String>? {
        matchesUrl(url)?.let { return it to "URL" }
        search?.let { matchesSearch(it)?.let { m -> return m to "SEARCH" } }
        title?.let { matchesTitle(it)?.let { m -> return m to "TITLE" } }
        return null
    }
}
