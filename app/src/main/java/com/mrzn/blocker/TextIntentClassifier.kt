/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Locale
import kotlin.math.exp

/**
 * Lightweight On-Device Text Intent AI (0 MB built-in + optional 2 MB TFLite drop-in).
 *
 * 1) If `assets/text_intent.tflite` (and optional `assets/text_vocab.txt`) is placed in the APK,
 *    it automatically loads and runs that quantized model using the existing TFLite runtime.
 * 2) Otherwise, it runs a calibrated dual-class logistic/Naive-Bayes text-intent scorer using
 *    strict word-boundary tokenization (eliminating substring bugs like ass->assets, bet->better)
 *    and contrasting harmful signals (from WordStore assets) against benign context signals
 *    (safe_words + coding/docs/news/shopping/education cues).
 */
object TextIntentClassifier {

    data class IntentScore(
        val probability: Float,
        val matchedSignals: List<String>,
        val benignSignals: Int,
        val usedTflite: Boolean,
        val tfliteProbability: Float = -1f,
        val knownVocabHits: Int = 0
    )

    private data class TfliteOut(val prob: Float, val knownHits: Int)

    private const val TFLITE_ASSET = "text_intent.tflite"
    private const val VOCAB_ASSET = "text_vocab.txt"
    private const val MAX_SEQ_LEN = 32
    private const val CACHE_MAX = 128
    private const val LOG_DEDUP_MS = 2_000L

    @Volatile private var initTried = false
    @Volatile private var interpreter: Interpreter? = null
    @Volatile private var vocab: Map<String, Int> = emptyMap()
    @Volatile private var inputLen = MAX_SEQ_LEN
    @Volatile private var outputSize = 1
    @Volatile private var lastLogKey = ""
    @Volatile private var lastLogAt = 0L

    private val lock = Any()
    private val tfliteCache = object : LinkedHashMap<String, TfliteOut>(CACHE_MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TfliteOut>?): Boolean =
            size > CACHE_MAX
    }

    // Generic harmless context terms (docs, engineering, education, commerce, news)
    // that down-weight single ambiguous keywords in multi-signal evaluation.
    private val BENIGN_CONTEXT_TOKENS = setOf(
        "android", "kotlin", "java", "python", "gradle", "github", "gitlab", "stackoverflow",
        "docs", "documentation", "developer", "api", "guide", "tutorial", "reference", "wiki",
        "wikipedia", "blog", "article", "news", "report", "research", "paper", "journal",
        "course", "lesson", "class", "school", "university", "college", "exam", "pdf",
        "intent", "compiler", "error", "debug", "build", "script", "code", "source", "library",
        "whitespace", "string", "regex", "symbol", "syntax", "method", "function", "asset",
        "assets", "sunglasses", "glasses", "eyewear", "jacket", "watch", "shoe", "shoes", "shirt",
        "price", "specs", "compare", "delivery", "warranty",
        "medical", "doctor", "health", "clinic", "hospital", "biology", "science", "history",
        "psychology", "definition", "meaning", "dictionary", "translate", "grammar", "quran",
        "islam", "islamic", "hadith", "dua", "salah", "namaz", "ramadan", "masjid", "mosque",
        "finance", "bank", "payment", "wallet", "invoice", "receipt", "salary", "budget",
        "cancel", "delete", "remove", "disable", "uninstall", "deactivate", "unsubscribe",
        "restrict", "prevent", "avoid", "quit", "stop", "block", "blocker", "ban",
        "exclusion", "recovery", "rehab", "addiction", "safety", "filter", "protection"
    )

    // Ambiguous dictionary words that should NOT block alone unless paired with another signal
    // or lacking any benign context.
    private val AMBIGUOUS_SINGLE_WORDS = setOf(
        "explicit", "stripping", "aviator", "escort", "webcam", "uncensored",
        "cashout", "realcash", "realmoney", "spins", "slots", "adult",
        "bet", "ass", "hot", "raw", "cam", "tit", "sin"
    )

    private val SPLIT_REGEX = Regex("[^a-z0-9\\u0980-\\u09FF]+")

    fun hasTfliteModel(ctx: Context? = null): Boolean {
        val appCtx = ctx ?: BlockerAccessibilityService.instance
        if (appCtx != null) {
            try { init(appCtx) } catch (_: Exception) {}
        }
        return interpreter != null && vocab.isNotEmpty()
    }

    fun init(ctx: Context) {
        if (initTried) return
        synchronized(lock) {
            if (initTried) return
            initTried = true
            val app = ctx.applicationContext
            try {
                val rootAssets = app.assets.list("")?.toSet() ?: emptySet()
                if (TFLITE_ASSET in rootAssets) {
                    val afd = app.assets.openFd(TFLITE_ASSET)
                    val mapped = afd.use { descriptor ->
                        FileInputStream(descriptor.fileDescriptor).use { stream ->
                            stream.channel.map(
                                FileChannel.MapMode.READ_ONLY,
                                descriptor.startOffset,
                                descriptor.declaredLength
                            )
                        }
                    }
                    val opts = Interpreter.Options().apply { setNumThreads(2) }
                    val interp = Interpreter(mapped, opts)
                    val inShape = interp.getInputTensor(0).shape()
                    val outShape = interp.getOutputTensor(0).shape()
                    inputLen = if (inShape.size >= 2) inShape[1].coerceIn(8, 256) else MAX_SEQ_LEN
                    outputSize = if (outShape.isNotEmpty()) outShape.last().coerceIn(1, 4) else 1
                    interpreter = interp

                    if (VOCAB_ASSET in rootAssets) {
                        val map = HashMap<String, Int>()
                        var idx = 1
                        app.assets.open(VOCAB_ASSET).bufferedReader().useLines { lines ->
                            lines.forEach { raw ->
                                val tok = raw.trim().lowercase(Locale.ROOT)
                                if (tok.isNotEmpty() && tok !in map) {
                                    map[tok] = idx++
                                }
                            }
                        }
                        vocab = map
                    }
                    AppLog.d("TEXT_AI", "Loaded optional $TFLITE_ASSET (in=$inputLen out=$outputSize vocab=${vocab.size})")
                }
            } catch (t: Throwable) {
                interpreter = null
                AppLog.d("TEXT_AI", "Using built-in calibrated text classifier (${t.message})")
            }
        }
    }

    /**
     * Tokenizes [raw] cleanly on all non-alphanumeric separators (URL punctuation, hyphens,
     * slashes, spaces, dots) so substrings inside normal words never match.
     */
    fun tokenize(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lowercase(Locale.ROOT)
            .split(SPLIT_REGEX)
            .filter { it.length >= 2 }
    }

    /**
     * Returns calibrated harmful-intent probability in [0.0, 1.0].
     * Uses optional `text_intent.tflite` when bundled; otherwise runs the built-in
     * word-boundary dual-class logistic scorer.
     */
    fun score(ctx: Context?, raw: String, isUrl: Boolean = false): IntentScore {
        if (raw.isBlank()) return IntentScore(0f, emptyList(), 0, false)
        val appCtx = ctx ?: BlockerAccessibilityService.instance
        if (appCtx != null) {
            try {
                WordStore.init(appCtx)
                init(appCtx)
            } catch (_: Exception) {}
        }

        val lower = raw.lowercase(Locale.ROOT)
        val tokens = tokenize(lower)
        if (tokens.isEmpty()) return IntentScore(0f, emptyList(), 0, false)

        // 1. Optional quantized TFLite text classifier (when user drops in assets/text_intent.tflite)
        val tfliteOut = runOptionalTflite(tokens)
        val statScore = scoreStatistical(tokens, lower, isUrl)

        if (tfliteOut != null) {
            val tfliteProb = tfliteOut.prob
            // Pure model decision when no block_words matched (avoid diluting with 0.35 * 0)
            val blended = if (statScore.matchedSignals.isEmpty()) {
                tfliteProb.coerceIn(0f, 1f)
            } else {
                (tfliteProb * 0.65f + statScore.probability * 0.35f).coerceIn(0f, 1f)
            }
            if (tfliteProb >= 0.40f || statScore.matchedSignals.isNotEmpty()) {
                logOnce(
                    "$isUrl|${lower.take(64)}",
                    String.format(
                        Locale.US,
                        "mode=TFLITE known=%d tflite=%.2f stat=%.2f blend=%.2f benign=%d hits=%s url=%s text=%s",
                        tfliteOut.knownHits,
                        tfliteProb,
                        statScore.probability,
                        blended,
                        statScore.benignSignals,
                        statScore.matchedSignals.joinToString(","),
                        isUrl,
                        lower.take(48)
                    )
                )
            }
            return IntentScore(
                probability = blended,
                matchedSignals = statScore.matchedSignals,
                benignSignals = statScore.benignSignals,
                usedTflite = true,
                tfliteProbability = tfliteProb,
                knownVocabHits = tfliteOut.knownHits
            )
        }
        if (statScore.matchedSignals.isNotEmpty()) {
            logOnce(
                "B|$isUrl|${lower.take(64)}",
                String.format(
                    Locale.US,
                    "mode=BUILTIN stat=%.2f benign=%d hits=%s url=%s text=%s",
                    statScore.probability,
                    statScore.benignSignals,
                    statScore.matchedSignals.joinToString(","),
                    isUrl,
                    lower.take(48)
                )
            )
        }
        return statScore
    }

    private fun logOnce(key: String, msg: String) {
        val now = System.currentTimeMillis()
        if (key == lastLogKey && now - lastLogAt < LOG_DEDUP_MS) return
        lastLogKey = key
        lastLogAt = now
        AppLog.d("TEXT_AI", msg)
    }

    private fun runOptionalTflite(tokens: List<String>): TfliteOut? {
        val interp = interpreter ?: return null
        val v = vocab
        if (v.isEmpty()) return null

        val ids = IntArray(inputLen)
        var knownHits = 0
        val limit = tokens.size.coerceAtMost(inputLen)
        for (i in 0 until limit) {
            val id = v[tokens[i]] ?: 0
            ids[i] = id
            if (id > 0) knownHits++
        }
        // Skip all-OOV inputs (e.g. Bangla/Hindi when using an English-only vocab) so fallback rules handle them
        if (knownHits == 0) return null

        val cacheKey = ids.joinToString(",")
        synchronized(lock) {
            tfliteCache[cacheKey]?.let { return it }
        }

        return try {
            synchronized(lock) {
                val inputBuf = ByteBuffer.allocateDirect(inputLen * 4).order(ByteOrder.nativeOrder())
                for (i in 0 until inputLen) {
                    inputBuf.putInt(ids[i])
                }
                inputBuf.rewind()
                val out = Array(1) { FloatArray(outputSize) }
                interp.run(inputBuf, out)
                val row = out[0]
                val prob = when (outputSize) {
                    1 -> row[0].coerceIn(0f, 1f)
                    else -> row.last().coerceIn(0f, 1f)
                }
                val result = TfliteOut(prob, knownHits)
                tfliteCache[cacheKey] = result
                result
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun scoreStatistical(tokens: List<String>, lower: String, isUrl: Boolean): IntentScore {
        val blockWords = WordStore.list("block_words")
        val safeWords = WordStore.list("safe_words")
        val tokenSet = tokens.toSet()

        val matched = LinkedHashSet<String>()
        var harmfulLogit = 0f
        var benignCount = 0

        // Benign signals: safe_words entries + generic engineering/docs/commerce/education tokens
        for (tok in tokenSet) {
            if (tok in BENIGN_CONTEXT_TOKENS) benignCount++
        }
        for (sw in safeWords) {
            if (sw.contains('.') || sw.length < 2) continue
            val isHit = if (sw.contains(' ') || sw.any { it.code >= 128 }) {
                lower.contains(sw)
            } else {
                sw in tokenSet
            }
            if (isHit) benignCount += 2
        }

        // Harmful signals: strict word-boundary matching only (never raw substring inside larger words)
        for (bw in blockWords) {
            if (bw.length < 3) continue
            val hit = if (bw.contains(' ') || bw.any { it.code >= 128 }) {
                lower.contains(bw)
            } else {
                bw in tokenSet
            }
            if (!hit) continue
            if (matched.add(bw)) {
                harmfulLogit += when {
                    bw in AMBIGUOUS_SINGLE_WORDS -> 1.15f
                    bw.contains(' ') -> 2.60f
                    bw.length >= 7 -> 2.35f
                    else -> 2.00f
                }
            }
        }

        if (matched.isEmpty()) {
            return IntentScore(0f, emptyList(), benignCount, false)
        }

        // Multi-signal boost when 2+ distinct harmful tokens co-occur
        if (matched.size >= 2) {
            harmfulLogit += 1.45f
        }

        // If a single URL segment contains an unambiguous bad token without benign context
        val urlPathBoost = if (isUrl && benignCount == 0 && matched.any { it !in AMBIGUOUS_SINGLE_WORDS }) 0.85f else 0f

        // Dual-class calibrated sigmoid logit (negative bias keeps single ambiguous terms safely below 0.55)
        val benignPenalty = (benignCount * 1.15f).coerceAtMost(4.5f)
        val z = -1.65f + harmfulLogit + urlPathBoost - benignPenalty
        val prob = (1.0 / (1.0 + exp(-z.toDouble()))).toFloat().coerceIn(0f, 1f)

        return IntentScore(
            probability = prob,
            matchedSignals = matched.toList(),
            benignSignals = benignCount,
            usedTflite = false
        )
    }
}
