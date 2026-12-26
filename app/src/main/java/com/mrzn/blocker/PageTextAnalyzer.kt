/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

object PageTextAnalyzer {

    data class PageText(
        val url: String,
        val title: String,
        val description: String,
        val body: String,
        val clickable: List<String> = emptyList()
    )

    data class Verdict(val reason: String, val kind: String)

    private const val MAX_NODES = 1500
    private const val MAX_CHARS = 12_000

    private class Entry(val node: AccessibilityNodeInfo, val groups: List<StringBuilder>)

    fun collect(root: AccessibilityNodeInfo): PageText {
        var url = ""
        var title = ""
        var fallbackTitle = ""
        val desc = StringBuilder()
        val body = StringBuilder()
        val groups = ArrayList<StringBuilder>()
        var descCount = 0
        var nodes = 0

        val stack = ArrayDeque<Entry>()
        stack.addLast(Entry(root, emptyList()))

        while (stack.isNotEmpty() && nodes < MAX_NODES && body.length < MAX_CHARS) {
            val e = stack.removeLast()
            val node = e.node
            var activeGroups = e.groups
            nodes++
            try {
                if (node.isPassword) continue
                if (!node.isVisibleToUser && node !== root) continue

                if (node.isClickable || node.isLongClickable) {
                    val own = StringBuilder()
                    groups.add(own)
                    activeGroups = activeGroups + own
                }

                val id = (node.viewIdResourceName ?: "").lowercase(Locale.ROOT)
                val text = node.text?.toString()?.trim() ?: ""
                val cd = node.contentDescription?.toString()?.trim() ?: ""

                if (activeGroups.isNotEmpty()) {
                    for (g in activeGroups) {
                        if (text.isNotEmpty()) g.append(text).append(' ')
                        if (cd.isNotEmpty() && cd != text) g.append(cd).append(' ')
                    }
                }

                if (url.isEmpty() && text.isNotEmpty()) {
                    val isUrlField = node.isEditable ||
                        id.contains("url_bar") || id.contains("location_bar") ||
                        id.contains("mozac_browser_toolbar_url_view") ||
                        id.contains("omnibar") || id.contains("address") ||
                        (id.contains("url") && !id.contains("title"))
                    if (isUrlField && UrlExtractor.looksLikeUrl(text)) url = text
                }

                if (text.length in 4..200) {
                    val heading = Build.VERSION.SDK_INT >= 28 && node.isHeading
                    if (title.isEmpty() && (heading || id.contains("title"))) title = text
                    if (fallbackTitle.isEmpty() && nodes < 60 && text.length in 8..120 && !UrlExtractor.looksLikeUrl(text)) {
                        fallbackTitle = text
                    }
                }

                if (text.length >= 40 && descCount < 8) {
                    desc.append(text.take(400)).append(' ')
                    descCount++
                }
                if (cd.length >= 20 && (id.contains("description") || id.contains("snippet") || id.contains("summary"))) {
                    desc.append(cd.take(400)).append(' ')
                }

                if (text.isNotEmpty()) body.append(text).append(' ')
                if (cd.isNotEmpty() && cd != text) body.append(cd).append(' ')

                val cc = node.childCount
                for (i in cc - 1 downTo 0) {
                    node.getChild(i)?.let { stack.addLast(Entry(it, activeGroups)) }
                }
            } catch (_: Exception) {}
        }

        return PageText(
            url = url,
            title = if (title.isNotEmpty()) title else fallbackTitle,
            description = desc.toString().trim(),
            body = body.toString().take(MAX_CHARS),
            clickable = groups.map { it.toString().trim() }.filter { it.isNotEmpty() }
        )
    }

    fun hasWord(hay: String, w: String): Boolean {
        if (w.isEmpty()) return false
        val ascii = w.all { it.code < 128 }
        var from = 0
        while (true) {
            val i = hay.indexOf(w, from)
            if (i < 0) return false
            if (!ascii) return true
            val before = if (i == 0) ' ' else hay[i - 1]
            val after = if (i + w.length >= hay.length) ' ' else hay[i + w.length]
            if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
            from = i + 1
        }
    }

    private fun hits(hay: String, words: Collection<String>): List<String> {
        val out = ArrayList<String>()
        for (w in words) if (hasWord(hay, w)) out.add(w)
        return out
    }

    private val SPACED = Regex("""\b[a-z](?:[\s._\-*]+[a-z]){2,}\b""")

    private fun normalize(raw: String): String {
        val t = SPACED.replace(raw.lowercase(Locale.ROOT)) { m -> m.value.filter { it.isLetter() } }
        val deleet = buildString(t.length) {
            for (ch in t) append(when (ch) {
                '0' -> 'o'; '1' -> 'i'; '3' -> 'e'; '4' -> 'a'; '5' -> 's'; '@' -> 'a'; '$' -> 's'
                else -> ch
            })
        }
        return if (deleet == t) t else "$t \n $deleet"
    }

    fun isEducational(text: String): Boolean = hasSafeWord(text)

    fun hasSafeWord(ctx: Context, t: String): Boolean {
        WordStore.init(ctx)
        return hasSafeWord(t)
    }

    /** Matches non-domain educational/protective safe words from safe_words.txt. */
    fun hasSafeWord(t: String): Boolean {
        if (t.isBlank()) return false
        val s = t.lowercase(Locale.ROOT)
        for (w in WordStore.list("safe_words")) {
            if (w.contains('.')) continue
            if (w.length < 2) continue
            if (w.contains(' ') || w.any { it.code >= 128 }) {
                if (s.contains(w)) return true
            } else if (hasWord(s, w)) {
                return true
            }
        }
        return false
    }

    @Volatile private var lexCache: List<String> = emptyList()
    @Volatile private var lexSize = -1

    private fun lexicon(ctx: Context): List<String> {
        return try {
            SearchFilterManager.init(ctx)
            val all = SearchFilterManager.getAll(ctx)
            if (all.size != lexSize) {
                lexCache = all.map { it.lowercase().trim() }.filter { it.length >= 2 }.distinct()
                lexSize = all.size
            }
            lexCache
        } catch (_: Exception) { emptyList() }
    }

    fun matchButton(ctx: Context, raw: String, includeUserWords: Boolean = true): Verdict? {
        if (raw.isBlank() || raw.length > 400) return null
        if (DomainHelper.isTrustedUrl(ctx, raw)) return null
        if (hasSafeWord(ctx, raw)) return null
        val t = normalize(raw)
        if (hasSafeWord(ctx, t)) return null

        val matched = hits(t, lexicon(ctx))
        val customWords = try { SearchFilterManager.getCustom(ctx).map { it.lowercase(Locale.ROOT).trim() }.toSet() } catch (_: Exception) { emptySet() }
        if (matched.any { it in customWords }) {
            return Verdict(matched.first { it in customWords }, "ADULT")
        }

        val hasModel = TextIntentClassifier.hasTfliteModel(ctx)
        if (matched.isEmpty()) {
            if (!hasModel || t.length < 6 || TextIntentClassifier.tokenize(t).size < 2) return null
            val intent = TextIntentClassifier.score(ctx, t, isUrl = false)
            if (intent.usedTflite && intent.knownVocabHits >= 1 && intent.benignSignals == 0 && intent.tfliteProbability >= 0.80f) {
                val tfStr = String.format(Locale.US, "%.2f", intent.tfliteProbability)
                return Verdict("AI_MODEL($tfStr)", "AI_TEXT")
            }
            return null
        }

        val intent = TextIntentClassifier.score(ctx, t, isUrl = false)
        if (intent.usedTflite) {
            if (intent.probability >= 0.58f || (matched.size >= 2 && intent.benignSignals == 0)) {
                return Verdict(matched.first(), "ADULT")
            }
            return null
        }
        if (matched.size >= 2 || intent.probability >= 0.58f) {
            return Verdict(matched.first(), "ADULT")
        }
        return null
    }

    fun matchText(ctx: Context, raw: String): Verdict? = matchButton(ctx, raw)

    fun evaluate(ctx: Context, p: PageText): Verdict? {
        if (p.url.isNotBlank() && DomainHelper.isTrustedUrl(ctx, p.url) && !UrlRewriter.isSearchEngineUrl(p.url)) {
            return null
        }

        // Exempt immediately if page title, URL, description, or ANY clickable text contains a safe word
        if (hasSafeWord(ctx, p.title) || hasSafeWord(ctx, p.url) || hasSafeWord(ctx, p.description)) {
            return null
        }
        if (p.clickable.any { hasSafeWord(ctx, it) }) {
            return null
        }

        val urlN = normalize(p.url)
        if (urlN.isNotBlank() && !hasSafeWord(ctx, urlN)) {
            val urlHits = ArrayList<String>()
            for (w in lexicon(ctx)) {
                if (w.length < 3) continue
                val matched = if (w.all { it.code < 128 } && !w.contains(' ')) {
                    hasWord(urlN, w)
                } else {
                    urlN.contains(w)
                }
                if (matched) urlHits.add(w)
            }
            if (urlHits.isNotEmpty()) {
                val intent = TextIntentClassifier.score(ctx, urlN, isUrl = true)
                if (urlHits.size >= 2 || intent.probability >= 0.62f) {
                    return Verdict(urlHits.first(), "ADULT")
                }
            }
        }
        for (g in p.clickable) matchButton(ctx, g)?.let { return it }
        return null
    }
}
