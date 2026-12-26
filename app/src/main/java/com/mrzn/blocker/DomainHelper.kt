/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import java.util.Locale

/**
 * Shared host normalization & trusted domain matcher backed by safe_words.txt.
 * Prevents false-positive blocking of government, academic, and allowlisted portals
 * such as https://efiling.dinajpurboard.gov.bd.
 */
object DomainHelper {

    private val HOST_REGEX = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+$")

    fun extractHost(raw: String): String {
        var s = raw.trim().lowercase(Locale.ROOT)
        if (s.isEmpty() || s.contains(' ') || s.contains('\n')) return ""
        s = s.substringAfter("://", s)
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfterLast('@').substringBefore(':')
        for (p in listOf("www.", "m.", "mobile.", "amp.")) {
            s = s.removePrefix(p)
        }
        s = s.trim('.')
        if (!HOST_REGEX.matches(s)) return ""
        val tld = s.substringAfterLast('.')
        if (tld.length < 2 || !tld.all { it.isLetter() }) return ""
        return s
    }

    fun isTrustedUrl(ctx: Context, rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        val host = extractHost(rawUrl)
        if (host.isEmpty()) return false
        return isTrustedHost(ctx, host)
    }

    fun isTrustedHost(ctx: Context, rawHost: String): Boolean {
        val host = extractHost(rawHost).ifEmpty { rawHost.trim().lowercase(Locale.ROOT) }
        if (host.isEmpty()) return false

        // Standard government, military, and educational TLDs/second-level domains
        val labels = host.split('.')
        if (labels.isNotEmpty()) {
            val tld = labels.last()
            val sld = if (labels.size >= 2) labels[labels.size - 2] else ""
            if (tld == "gov" || tld == "edu" || tld == "mil") return true
            if (sld == "gov" || sld == "edu" || sld == "ac" || sld == "mil") return true
        }

        // Entries from safe_words.txt that represent domains or suffixes
        val safeEntries = WordStore.list(ctx, "safe_words")
        for (entry in safeEntries) {
            if (!entry.contains('.')) continue
            val clean = entry.removePrefix(".")
            if (clean.isEmpty()) continue
            if (host == clean || host.endsWith(".$clean")) {
                return true
            }
        }
        return false
    }
}
