package com.glidehive.keyboard

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class QuickPhrase(
    val trigger: String,
    val expansion: String
)

class PhraseEngine(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Local learned frequency maps (strictly on-device)
    private val learnedBigrams = mutableMapOf<String, MutableMap<String, Int>>()
    private val learnedTrigrams = mutableMapOf<String, MutableMap<String, Int>>()
    private val learnedWordCounts = mutableMapOf<String, Int>()
    private val quickPhrases = mutableListOf<QuickPhrase>()

    init {
        loadFromPrefs()
    }

    // -------------------------------------------------------------------------
    // 1. Auto-Capitalisation ("I", contractions, sentence starts)
    // -------------------------------------------------------------------------
    fun fixAutoCapitalization(word: String, isSentenceStart: Boolean): String {
        if (word.isEmpty()) return word
        val lower = word.lowercase(Locale.getDefault())

        // Always capitalise standalone "I" and common "I" contractions
        val pronounFix = I_CONTRACTIONS[lower]
        if (pronounFix != null) return pronounFix

        // Capitalise first letter at sentence start (unless user already typed uppercase)
        if (isSentenceStart && word[0].isLowerCase()) {
            return word.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
        return word
    }

    // -------------------------------------------------------------------------
    // 2. Smart Full-Stop Auto-Spacing (Sentence vs. URL / Email / Decimal)
    // -------------------------------------------------------------------------
    fun shouldAutoSpaceAfterPeriod(textBeforeCursor: String, isUrlOrEmailField: Boolean): Boolean {
        if (isUrlOrEmailField) return false
        if (textBeforeCursor.isEmpty()) return false

        val lastChar = textBeforeCursor.last()
        // Don't space after numbers (e.g. 14.50) or consecutive dots (...)
        if (lastChar.isDigit() || lastChar == '.') return false

        // Inspect current token before the dot
        val token = textBeforeCursor.takeLastWhile { !it.isWhitespace() }.lowercase(Locale.getDefault())
        if (token.isEmpty()) return false
        if (token.contains("@") || token.contains("://") || token.contains(".")) return false
        if (token == "www" || token == "http" || token == "https" || token == "mr" || token == "mrs" || token == "dr") {
            return false
        }
        return lastChar.isLetter()
    }

    fun shouldRetractSpaceBeforeTld(textBeforeCursor: String, committedWord: String): Boolean {
        if (!textBeforeCursor.endsWith(". ")) return false
        return committedWord.lowercase(Locale.getDefault()) in COMMON_TLDS
    }

    // -------------------------------------------------------------------------
    // 3. Quick-Phrase Shortcuts (Addresses, Emails, Sign-Offs)
    // -------------------------------------------------------------------------
    fun getQuickPhrases(): List<QuickPhrase> = quickPhrases.toList()

    fun addOrUpdateQuickPhrase(trigger: String, expansion: String) {
        val cleanTrigger = trigger.trim().lowercase(Locale.getDefault())
        val cleanExpansion = expansion.trim()
        if (cleanTrigger.isEmpty() || cleanExpansion.isEmpty()) return

        quickPhrases.removeAll { it.trigger == cleanTrigger }
        quickPhrases.add(0, QuickPhrase(cleanTrigger, cleanExpansion))
        saveQuickPhrases()
    }

    fun removeQuickPhrase(trigger: String) {
        val cleanTrigger = trigger.trim().lowercase(Locale.getDefault())
        quickPhrases.removeAll { it.trigger == cleanTrigger }
        saveQuickPhrases()
    }

    // -------------------------------------------------------------------------
    // 4. Next-Word & Phrase Prediction (Trigram -> Bigram -> Quick Phrase)
    // -------------------------------------------------------------------------
    fun predictNextWords(
        lastTwoWords: List<String>,
        currentPrefix: String = "",
        maxResults: Int = 3
    ): List<String> {
        val results = LinkedHashSet<String>()
        val cleanPrefix = currentPrefix.trim().lowercase(Locale.getDefault())

        // A. Quick-Phrase triggers take priority when typing a trigger or starting word
        if (cleanPrefix.length >= 2) {
            for (qp in quickPhrases) {
                if (qp.trigger == cleanPrefix || qp.trigger.startsWith(cleanPrefix)) {
                    results.add(qp.expansion)
                    if (results.size >= maxResults) return results.toList()
                }
            }
        } else if (lastTwoWords.isNotEmpty()) {
            val last = lastTwoWords.last().lowercase(Locale.getDefault())
            for (qp in quickPhrases) {
                val firstWord = qp.expansion.substringBefore(' ').lowercase(Locale.getDefault())
                if (qp.trigger == last || (firstWord == last && qp.expansion.contains(' '))) {
                    val remainder = if (firstWord == last) {
                        qp.expansion.substringAfter(' ').trim()
                    } else {
                        qp.expansion
                    }
                    if (remainder.isNotEmpty()) {
                        results.add(remainder)
                        if (results.size >= maxResults) return results.toList()
                    }
                }
            }
        }

        val w2 = lastTwoWords.lastOrNull()?.lowercase(Locale.getDefault())
        val w1 = if (lastTwoWords.size >= 2) lastTwoWords[lastTwoWords.size - 2].lowercase(Locale.getDefault()) else null

        val scored = mutableMapOf<String, Double>()

        // B. Learned trigrams (highest personal relevance)
        if (w1 != null && w2 != null) {
            val key = "$w1 $w2"
            learnedTrigrams[key]?.forEach { (word, count) ->
                if (matchesPrefix(word, cleanPrefix)) {
                    scored[word] = (scored[word] ?: 0.0) + (count * 12.0) + 25.0
                }
            }
            BUILTIN_TRIGRAMS[key]?.forEachIndexed { idx, word ->
                if (matchesPrefix(word, cleanPrefix)) {
                    scored[word] = (scored[word] ?: 0.0) + (18.0 - idx * 3.0)
                }
            }
        }

        // C. Learned & built-in bigrams
        if (w2 != null) {
            learnedBigrams[w2]?.forEach { (word, count) ->
                if (matchesPrefix(word, cleanPrefix)) {
                    scored[word] = (scored[word] ?: 0.0) + (count * 6.0) + 10.0
                }
            }
            BUILTIN_BIGRAMS[w2]?.forEachIndexed { idx, word ->
                if (matchesPrefix(word, cleanPrefix)) {
                    scored[word] = (scored[word] ?: 0.0) + (12.0 - idx * 2.0)
                }
            }
        }

        // D. Prefix fallback against learned words + built-in common vocabulary
        if (cleanPrefix.isNotEmpty()) {
            learnedWordCounts.forEach { (word, count) ->
                if (matchesPrefix(word, cleanPrefix)) {
                    scored[word] = (scored[word] ?: 0.0) + (count * 2.5) + 4.0
                }
            }
            COMMON_VOCAB.forEachIndexed { idx, word ->
                if (matchesPrefix(word, cleanPrefix)) {
                    val baseScore = 5.0 - (idx.toDouble() / COMMON_VOCAB.size) * 3.0
                    scored[word] = (scored[word] ?: 0.0) + baseScore
                }
            }
        } else if (scored.isEmpty()) {
            STARTER_WORDS.forEachIndexed { idx, word ->
                scored[word] = 5.0 - idx * 0.5
            }
        }

        scored.entries
            .sortedByDescending { it.value }
            .forEach { (word, _) ->
                if (results.size < maxResults) {
                    val display = fixAutoCapitalization(word, isSentenceStart = false)
                    results.add(display)
                }
            }

        return results.toList()
    }

    // -------------------------------------------------------------------------
    // 5. Glide Guide: Next-Letter Glow Weights ('A'..'Z' -> 0.0f..1.0f)
    // -------------------------------------------------------------------------
    fun predictNextLettersForGlideGuide(
        currentPrefix: String,
        lastWord: String? = null,
        maxGlowingKeys: Int = 5
    ): Map<Char, Float> {
        val cleanPrefix = currentPrefix.trim().lowercase(Locale.getDefault())
        val letterScores = mutableMapOf<Char, Double>()

        if (cleanPrefix.isEmpty()) {
            // Subtle hint for starting letter of the most likely next word
            val nextWords = predictNextWords(
                lastTwoWords = if (lastWord != null) listOf(lastWord) else emptyList(),
                currentPrefix = "",
                maxResults = 6
            )
            nextWords.forEachIndexed { idx, phrase ->
                val ch = phrase.firstOrNull()?.uppercaseChar() ?: return@forEachIndexed
                if (ch in 'A'..'Z') {
                    letterScores[ch] = (letterScores[ch] ?: 0.0) + (6.0 - idx)
                }
            }
        } else {
            val nextIdx = cleanPrefix.length
            // Personal learned words get a strong boost
            learnedWordCounts.forEach { (word, count) ->
                if (word.length > nextIdx && word.startsWith(cleanPrefix)) {
                    val ch = word[nextIdx].uppercaseChar()
                    if (ch in 'A'..'Z') {
                        letterScores[ch] = (letterScores[ch] ?: 0.0) + (count * 4.0) + 6.0
                    }
                }
            }
            // Built-in frequency vocabulary
            COMMON_VOCAB.forEachIndexed { idx, word ->
                if (word.length > nextIdx && word.startsWith(cleanPrefix)) {
                    val ch = word[nextIdx].uppercaseChar()
                    if (ch in 'A'..'Z') {
                        val weight = 4.0 - (idx.toDouble() / COMMON_VOCAB.size) * 2.5
                        letterScores[ch] = (letterScores[ch] ?: 0.0) + weight
                    }
                }
            }
        }

        if (letterScores.isEmpty()) return emptyMap()
        val topEntries = letterScores.entries
            .sortedByDescending { it.value }
            .take(maxGlowingKeys)
        val maxVal = topEntries.first().value.coerceAtLeast(1.0)

        return topEntries.associate { (ch, score) ->
            ch to (score / maxVal).toFloat().coerceIn(0.25f, 1.0f)
        }
    }

    // -------------------------------------------------------------------------
    // 6. On-Device Learning (Automatically Skipped in Sensitive Fields)
    // -------------------------------------------------------------------------
    fun learnCommittedWord(
        previousTwoWords: List<String>,
        committedWord: String,
        isSensitiveField: Boolean
    ) {
        if (isSensitiveField) return
        val clean = committedWord.trim().lowercase(Locale.getDefault())
        // Skip numbers, symbols, emails, URLs, or single stray characters (except 'i' and 'a')
        if (clean.isEmpty() || clean.length > 28) return
        if (clean.length == 1 && clean != "i" && clean != "a") return
        if (!clean.all { it.isLetter() || it == '\'' || it == '-' }) return

        learnedWordCounts[clean] = (learnedWordCounts[clean] ?: 0) + 1

        val prev1 = previousTwoWords.lastOrNull()?.lowercase(Locale.getDefault())
        if (prev1 != null && prev1.all { it.isLetter() || it == '\'' }) {
            val map = learnedBigrams.getOrPut(prev1) { mutableMapOf() }
            map[clean] = (map[clean] ?: 0) + 1
        }

        if (previousTwoWords.size >= 2) {
            val prev0 = previousTwoWords[previousTwoWords.size - 2].lowercase(Locale.getDefault())
            if (prev1 != null && prev0.all { it.isLetter() || it == '\'' } && prev1.all { it.isLetter() || it == '\'' }) {
                val key = "$prev0 $prev1"
                val map = learnedTrigrams.getOrPut(key) { mutableMapOf() }
                map[clean] = (map[clean] ?: 0) + 1
            }
        }

        pruneIfNeeded()
        saveLearnedData()
    }

    fun clearLearnedPhrases() {
        learnedBigrams.clear()
        learnedTrigrams.clear()
        learnedWordCounts.clear()
        prefs.edit()
            .remove(KEY_BIGRAMS)
            .remove(KEY_TRIGRAMS)
            .remove(KEY_WORDS)
            .apply()
    }

    fun getLearnedPhraseCount(): Int =
        learnedBigrams.values.sumOf { it.size } + learnedTrigrams.values.sumOf { it.size }

    // -------------------------------------------------------------------------
    // Persistence Helpers (Strictly Local SharedPreferences)
    // -------------------------------------------------------------------------
    private fun matchesPrefix(candidate: String, prefix: String): Boolean {
        if (prefix.isEmpty()) return true
        return candidate.lowercase(Locale.getDefault()).startsWith(prefix)
    }

    private fun pruneIfNeeded() {
        if (learnedBigrams.size > MAX_CONTEXT_KEYS) {
            val keysToDrop = learnedBigrams.entries
                .sortedBy { it.value.values.sum() }
                .take(learnedBigrams.size - MAX_CONTEXT_KEYS)
                .map { it.key }
            keysToDrop.forEach { learnedBigrams.remove(it) }
        }
        if (learnedTrigrams.size > MAX_CONTEXT_KEYS) {
            val keysToDrop = learnedTrigrams.entries
                .sortedBy { it.value.values.sum() }
                .take(learnedTrigrams.size - MAX_CONTEXT_KEYS)
                .map { it.key }
            keysToDrop.forEach { learnedTrigrams.remove(it) }
        }
    }

    private fun saveLearnedData() {
        prefs.edit()
            .putString(KEY_BIGRAMS, encodeNestedMap(learnedBigrams))
            .putString(KEY_TRIGRAMS, encodeNestedMap(learnedTrigrams))
            .putString(KEY_WORDS, JSONObject(learnedWordCounts as Map<*, *>).toString())
            .apply()
    }

    private fun saveQuickPhrases() {
        val arr = JSONArray()
        quickPhrases.forEach { qp ->
            arr.put(JSONObject().apply {
                put("t", qp.trigger)
                put("e", qp.expansion)
            })
        }
        prefs.edit().putString(KEY_QUICK_PHRASES, arr.toString()).apply()
    }

    private fun loadFromPrefs() {
        decodeNestedMap(prefs.getString(KEY_BIGRAMS, null), learnedBigrams)
        decodeNestedMap(prefs.getString(KEY_TRIGRAMS, null), learnedTrigrams)

        prefs.getString(KEY_WORDS, null)?.let { raw ->
            try {
                val obj = JSONObject(raw)
                obj.keys().forEach { k -> learnedWordCounts[k] = obj.optInt(k, 1) }
            } catch (_: Exception) { }
        }

        quickPhrases.clear()
        prefs.getString(KEY_QUICK_PHRASES, null)?.let { raw ->
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    quickPhrases.add(QuickPhrase(item.getString("t"), item.getString("e")))
                }
            } catch (_: Exception) { }
        }
    }

    private fun encodeNestedMap(source: Map<String, Map<String, Int>>): String {
        val root = JSONObject()
        source.forEach { (k, inner) ->
            val obj = JSONObject()
            inner.forEach { (w, c) -> obj.put(w, c) }
            root.put(k, obj)
        }
        return root.toString()
    }

    private fun decodeNestedMap(raw: String?, target: MutableMap<String, MutableMap<String, Int>>) {
        if (raw.isNullOrEmpty()) return
        try {
            val root = JSONObject(raw)
            root.keys().forEach { k ->
                val innerObj = root.getJSONObject(k)
                val innerMap = mutableMapOf<String, Int>()
                innerObj.keys().forEach { w -> innerMap[w] = innerObj.optInt(w, 1) }
                target[k] = innerMap
            }
        } catch (_: Exception) { }
    }

    companion object {
        private const val PREFS_NAME = "glidehive_phrase_engine"
        private const val KEY_BIGRAMS = "learned_bigrams"
        private const val KEY_TRIGRAMS = "learned_trigrams"
        private const val KEY_WORDS = "learned_words"
        private const val KEY_QUICK_PHRASES = "quick_phrases"
        private const val MAX_CONTEXT_KEYS = 450

        private val I_CONTRACTIONS = mapOf(
            "i" to "I",
            "i'm" to "I'm",
            "i've" to "I've",
            "i'll" to "I'll",
            "i'd" to "I'd"
        )

        private val COMMON_TLDS = setOf(
            "com", "au", "org", "net", "edu", "gov", "io", "co", "uk", "nz", "app", "dev"
        )

        private val STARTER_WORDS = listOf("I", "Thanks", "Hi", "Hey", "Hope", "Sounds")

        // Day-one offline trigrams (including everyday & Aussie expressions)
        private val BUILTIN_TRIGRAMS = mapOf(
            "have a" to listOf("wonderful", "great", "good", "lovely"),
            "a wonderful" to listOf("day", "weekend", "time", "evening"),
            "a great" to listOf("day", "weekend", "time", "idea"),
            "on my" to listOf("way", "phone", "own"),
            "let me" to listOf("know", "check", "see"),
            "how are" to listOf("you", "things", "we"),
            "looking forward" to listOf("to", "seeing"),
            "catch up" to listOf("soon", "later", "tomorrow", "this"),
            "thank you" to listOf("so", "very", "for"),
            "thanks so" to listOf("much"),
            "no worries" to listOf("at", "mate", "happy"),
            "see you" to listOf("soon", "later", "tomorrow", "there"),
            "talk to" to listOf("you", "them", "him", "her"),
            "hope you" to listOf("have", "are", "had", "enjoy"),
            "sounds like" to listOf("a", "it", "fun"),
            "all good" to listOf("thanks", "here", "mate"),
            "this arvo" to listOf("if", "for", "at")
        )

        // Day-one offline bigrams
        private val BUILTIN_BIGRAMS = mapOf(
            "i" to listOf("am", "have", "will", "think", "love", "just"),
            "i'm" to listOf("on", "going", "just", "happy", "not"),
            "have" to listOf("a", "you", "to", "been"),
            "hope" to listOf("you", "this", "all", "everything"),
            "no" to listOf("worries", "problem", "thanks", "way"),
            "thank" to listOf("you"),
            "thanks" to listOf("so", "for", "again", "mate"),
            "good" to listOf("morning", "afternoon", "evening", "luck", "to"),
            "see" to listOf("you", "if", "what", "how"),
            "catch" to listOf("up", "you"),
            "on" to listOf("my", "the", "your", "it"),
            "in" to listOf("the", "touch", "a", "melbourne"),
            "to" to listOf("the", "you", "be", "get", "see", "do"),
            "for" to listOf("the", "your", "a", "me", "us"),
            "are" to listOf("you", "we", "they", "there"),
            "how" to listOf("are", "is", "about", "did", "was"),
            "sounds" to listOf("good", "great", "like", "awesome"),
            "happy" to listOf("to", "help", "birthday", "with"),
            "just" to listOf("wanted", "checking", "about", "got", "sent"),
            "please" to listOf("let", "find", "send", "call")
        )

        // Core high-frequency English vocabulary for prefix completion & Glide Guide glow
        private val COMMON_VOCAB = listOf(
            "the", "and", "that", "have", "for", "not", "with", "you", "this", "but",
            "his", "from", "they", "say", "her", "she", "will", "one", "all", "would",
            "there", "their", "what", "out", "about", "who", "get", "which", "when", "make",
            "can", "like", "time", "just", "him", "know", "take", "people", "into", "year",
            "your", "good", "some", "could", "them", "see", "other", "than", "then", "now",
            "look", "only", "come", "its", "over", "think", "also", "back", "after", "use",
            "two", "how", "our", "work", "first", "well", "way", "even", "new", "want",
            "because", "any", "these", "give", "day", "most", "great", "wonderful", "morning",
            "afternoon", "evening", "weekend", "tomorrow", "today", "tonight", "thanks",
            "thank", "please", "sorry", "worries", "arvo", "mate", "happy", "love", "hope",
            "family", "home", "address", "email", "phone", "call", "message", "text", "send",
            "sent", "check", "checking", "ready", "soon", "later", "catch", "meeting", "coffee",
            "tea", "lunch", "dinner", "drive", "driving", "deliver", "delivery", "pickup",
            "order", "invoice", "quote", "freight", "truck", "pallet", "schedule", "confirm",
            "awesome", "fantastic", "brilliant", "perfect", "sounds", "sure", "definitely",
            "actually", "probably", "already", "always", "never", "really", "very", "much",
            "many", "more", "before", "around", "through", "between", "under", "still", "where",
            "while", "should", "might", "must", "need", "going", "doing", "having", "looking",
            "working", "coming", "getting", "thinking", "feeling", "waiting", "trying", "using",
            "glidehive", "keyboard", "android", "pixel", "melbourne", "australia", "victoria"
        )
    }
}
