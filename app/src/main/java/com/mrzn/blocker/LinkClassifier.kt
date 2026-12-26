/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import java.util.Locale

/**
 * Multi-signal URL classifier combining:
 *  1) Universal word-boundary matching (never raw substring inside benign words)
 *  2) Multi-signal scoring (exact domains/risky TLDs block immediately; a single ambiguous word alone does not)
 *  3) Lightweight on-device TextIntentClassifier (0 MB calibrated model + optional 2 MB TFLite drop-in)
 */
object LinkClassifier {

    data class Result(
        val score: Float,
        val reason: String,
        val keyword: String
    )

    private val riskyTlds get() = WordStore.list("blocklist/risky_tlds")
    private val blockTokens get() = WordStore.list("block_words")

    private fun tokenIn(lower: String, tok: String): Boolean =
        if (tok.all { it.code < 128 } && !tok.contains(' ')) {
            PageTextAnalyzer.hasWord(lower, tok)
        } else {
            lower.contains(tok)
        }

    fun scoreUrl(url: String): Result {
        if (url.isBlank() || url.length < 5) {
            return Result(0f, "empty", "")
        }

        val ctx = BlockerAccessibilityService.instance
        if (ctx != null) {
            WordStore.init(ctx)
            if (!UrlRewriter.isSearchEngineUrl(url) && DomainHelper.isTrustedUrl(ctx, url)) {
                return Result(0f, "trusted", "")
            }
        }

        val lower = url.lowercase(Locale.ROOT)
        val host = DomainHelper.extractHost(lower)

        // Direct govt/edu/mil safeguard even without Context
        val labels = host.split('.')
        val tld = labels.lastOrNull() ?: ""
        val sld = if (labels.size >= 2) labels[labels.size - 2] else ""
        if (tld == "gov" || tld == "edu" || tld == "mil" || sld == "gov" || sld == "edu" || sld == "ac" || sld == "mil") {
            return Result(0f, "trusted-tld", "")
        }

        if (GamblingAppManager.isGamblingUrl(url)) {
            return Result(1.0f, "gambling-domain", "Gambling Site")
        }

        // Exempt non-search URLs containing safe words unless explicitly blacklisted
        if (!UrlRewriter.isSearchEngineUrl(url) && PageTextAnalyzer.hasSafeWord(lower)) {
            return Result(0f, "safe-context", "")
        }

        var score = 0f
        var domainHit = false
        val reasons = StringBuilder()

        // 1. Risky TLD (strong structural signal)
        val riskyTld = riskyTlds.firstOrNull {
            val clean = if (it.startsWith(".")) it else ".$it"
            host.endsWith(clean) || lower.contains("$clean/")
        }
        if (riskyTld != null) {
            score += 0.70f
            reasons.append("tld$riskyTld ")
        }

        // 2. Universal word-boundary block tokens (1 word = +0.30, 2+ distinct words = +0.60..0.75)
        var strongHits = 0
        var matchedStrong = ""
        for (tok in blockTokens) {
            if (tok.length < 3) continue
            if (tokenIn(lower, tok)) {
                strongHits++
                if (matchedStrong.isEmpty()) matchedStrong = tok
            }
        }
        if (strongHits > 0) {
            score += (strongHits * 0.30f).coerceAtMost(0.75f)
            reasons.append("k=$matchedStrong($strongHits) ")
        }

        // 3. Random high-entropy link path + bad token
        val pathSegments = lower.split("/", "?", "&", "=", "#", ".").filter { it.length > 5 }
        val hasRandom = pathSegments.any { seg -> seg.length > 18 && seg.matches(Regex("^[a-z0-9]+$")) }
        if (hasRandom && strongHits > 0) {
            score += 0.14f
            reasons.append("rand ")
        }

        // 4. Deep subdomain + bad token
        if (host.count { it == '.' } >= 3 && strongHits > 0) {
            score += 0.10f
            reasons.append("sub ")
        }

        // 5. Explicit blocklist / weighted modern pattern match
        try {
            val bl = UrlBlocklist.matchDetailed(url)
            if (bl != null) {
                if (!bl.isHardBlock) {
                    score = maxOf(score, bl.score)
                } else {
                    score = 1.0f
                    domainHit = true
                }
                reasons.append("blocklist=${bl.label} ")
            }
        } catch (_: Exception) {}

        // 6. On-device TextIntentClassifier (combines benign context vs harmful intent)
        if (!domainHit) {
            val intent = TextIntentClassifier.score(ctx, lower, isUrl = true)
            if (intent.probability >= 0.65f) {
                score = maxOf(score, (0.30f + intent.probability * 0.65f).coerceAtMost(0.95f))
                reasons.append("ai=%.2f ".format(intent.probability))
            } else if (intent.benignSignals >= 1 && riskyTld == null && strongHits <= 1) {
                // Benign engineering/docs/shopping/education context suppresses a lone ambiguous word
                score *= 0.45f
                reasons.append("benign(${intent.benignSignals}) ")
            }
        }

        // 7. User-defined custom words explicitly added by the user always carry strong weight
        val customHit = if (ctx != null) {
            SearchFilterManager.getCustom(ctx).firstOrNull { cw ->
                val w = cw.trim().lowercase(Locale.ROOT)
                w.length >= 2 && tokenIn(lower, w)
            }
        } else null
        if (customHit != null) {
            score += 0.70f
            reasons.append("custom=$customHit ")
        }

        // 8. Allowlisted domain in safe_words.txt
        if (BlockedWords.ALLOW_LIST.any {
                val e = it.removePrefix(".").lowercase()
                e.contains('.') && host.isNotEmpty() && (host == e || host.endsWith(".$e"))
            }) {
            score = 0f
            reasons.clear()
            reasons.append("allowed ")
        }

        // 9. Educational / protective context exemption
        if (!domainHit && PageTextAnalyzer.hasSafeWord(lower)) {
            score = 0f
            reasons.clear()
            reasons.append("safe-context ")
        }

        return Result(
            score = score.coerceIn(0f, 1f),
            reason = reasons.toString().trim(),
            keyword = matchedStrong.ifBlank { customHit ?: "" }
        )
    }

    fun scoreUrlOnly(url: String): Float = scoreUrl(url).score

    fun combined(urlScore: Float, visualScore: Float): Float =
        (urlScore * 0.6f + visualScore * 0.4f).coerceIn(0f, 1f)

    fun threshold(): Float = 0.55f
}
