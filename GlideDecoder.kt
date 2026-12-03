package com.glidehive.keyboard

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

data class HexKeyDef(
    val key: Char,
    val alt: String,
    val tier: Int,
    val row: Int,
    val col: Int,
    val ux: Float,
    val uy: Float
)

object GlideHiveLayout {
    private const val ROW_DY = 0.866f

    val keys: List<HexKeyDef> = buildList {
        val rows = listOf(
            0.5f to listOf(
                Triple('w', "1", 3), Triple('c', "2", 2), Triple('h', "3", 1),
                Triple('r', "4", 1), Triple('o', "5", 2), Triple('f', "6", 2)
            ),
            0.0f to listOf(
                Triple('v', "7", 3), Triple('l', "8", 2), Triple('t', "9", 1),
                Triple('e', "0", 0), Triple('a', "@", 1), Triple('u', "#", 2), Triple('p', "$", 3)
            ),
            0.5f to listOf(
                Triple('y', "%", 3), Triple('s', "&", 2), Triple('i', "-", 1),
                Triple('n', "+", 1), Triple('d', "(", 2), Triple('m', ")", 3)
            ),
            0.0f to listOf(
                Triple('q', "!", 3), Triple('k', "?", 3), Triple('b', ",", 3),
                Triple('g', ".", 2), Triple('x', "'", 3), Triple('j', "/", 3), Triple('z', ":", 3)
            )
        )
        rows.forEachIndexed { r, (offset, items) ->
            items.forEachIndexed { c, (k, alt, tier) ->
                add(HexKeyDef(k, alt, tier, r, c, c + offset, r * ROW_DY))
            }
        }
    }

    val unitPos: Map<Char, Pair<Float, Float>> = keys.associate { it.key to (it.ux to it.uy) }
}

class GlideDecoder {
    private class WordTemplate(
        val display: String,
        val lowerPath: String,
        val sx: Float,
        val sy: Float,
        val ex: Float,
        val ey: Float,
        val rawX: FloatArray,
        val rawY: FloatArray,
        val resX: FloatArray,
        val resY: FloatArray,
        val wLen: Float,
        val freqPen: Float
    )

    private val lock = Any()
    @Volatile
    private var templates: List<WordTemplate> = emptyList()
    private val knownLower = HashSet<String>(24000)

    fun loadDictionary(context: Context, userWords: List<String>) {
        val loaded = ArrayList<WordTemplate>(22500)
        val seen = HashSet<String>(24000)

        // Personal user words get top-tier priority so saved names decode cleanly
        userWords.forEachIndexed { idx, w ->
            val tpl = buildTemplate(w, rank = 4 + idx)
            if (tpl != null && seen.add(tpl.lowerPath)) {
                loaded.add(tpl)
            }
        }

        try {
            context.assets.open("words.txt").use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    var rank = 0
                    var line = reader.readLine()
                    while (line != null) {
                        val word = line.trim()
                        if (word.length >= 2) {
                            val tpl = buildTemplate(word, rank)
                            if (tpl != null && seen.add(tpl.lowerPath)) {
                                loaded.add(tpl)
                                rank++
                            }
                        }
                        line = reader.readLine()
                    }
                }
            }
        } catch (_: Exception) {
            // Fallback minimal core words if asset fails
            listOf("the", "and", "you", "for", "that", "with", "this", "have", "thanks", "hello")
                .forEachIndexed { i, w ->
                    val tpl = buildTemplate(w, i)
                    if (tpl != null && seen.add(tpl.lowerPath)) loaded.add(tpl)
                }
        }

        synchronized(lock) {
            templates = loaded
            knownLower.clear()
            knownLower.addAll(seen)
        }
    }

    fun addCustomWord(word: String) {
        val tpl = buildTemplate(word.trim(), rank = 4) ?: return
        synchronized(lock) {
            val updated = ArrayList<WordTemplate>(templates.size + 1)
            updated.add(tpl)
            for (existing in templates) {
                if (existing.lowerPath != tpl.lowerPath) {
                    updated.add(existing)
                }
            }
            templates = updated
            knownLower.add(tpl.lowerPath)
        }
    }

    fun isKnown(word: String): Boolean {
        val path = sanitizePathKey(word)
        if (path.length < 2) return true
        synchronized(lock) {
            return knownLower.contains(path)
        }
    }

    fun decode(unitX: FloatArray, unitY: FloatArray, count: Int, maxResults: Int = 4): List<String> {
        val list = templates
        if (count < 2 || list.isEmpty()) return emptyList()

        val uResX = FloatArray(N_PTS)
        val uResY = FloatArray(N_PTS)
        resample(unitX, unitY, count, uResX, uResY)

        val uSx = unitX[0]
        val uSy = unitY[0]
        val uEx = unitX[count - 1]
        val uEy = unitY[count - 1]

        var uLen = 0f
        for (i in 1 until count) {
            uLen += hypot(unitX[i] - unitX[i - 1], unitY[i] - unitY[i - 1])
        }

        val bestWords = arrayOfNulls<String>(maxResults)
        val bestScores = FloatArray(maxResults) { Float.MAX_VALUE }
        var bestCount = 0
        val maxEndSq = 1.55f * 1.55f

        for (idx in list.indices) {
            val tpl = list[idx]
            val dsx = uSx - tpl.sx
            val dsy = uSy - tpl.sy
            val dsSq = dsx * dsx + dsy * dsy
            if (dsSq > maxEndSq) continue

            val dex = uEx - tpl.ex
            val dey = uEy - tpl.ey
            val deSq = dex * dex + dey * dey
            if (deSq > maxEndSq) continue

            // Pointwise average shape error
            var pErr = 0f
            val wResX = tpl.resX
            val wResY = tpl.resY
            for (i in 0 until N_PTS) {
                val dx = uResX[i] - wResX[i]
                val dy = uResY[i] - wResY[i]
                pErr += sqrt(dx * dx + dy * dy)
            }
            pErr /= N_PTS

            // Early reject if pointwise error alone already beats worst slot
            val worst = if (bestCount == maxResults) bestScores[maxResults - 1] else Float.MAX_VALUE
            val baseScore = 0.55f * pErr + tpl.freqPen
            if (baseScore >= worst) continue

            // Coverage error: ensure user path passed near each letter of candidate
            var covErr = 0f
            val rawX = tpl.rawX
            val rawY = tpl.rawY
            val rLen = rawX.size
            for (r in 0 until rLen) {
                val rx = rawX[r]
                val ry = rawY[r]
                var minSq = Float.MAX_VALUE
                for (i in 0 until N_PTS) {
                    val dx = uResX[i] - rx
                    val dy = uResY[i] - ry
                    val sq = dx * dx + dy * dy
                    if (sq < minSq) minSq = sq
                }
                covErr += sqrt(minSq)
            }
            covErr /= rLen

            val lErr = abs(uLen - tpl.wLen) / max(max(uLen, tpl.wLen), 1.0f)
            val endErr = 0.5f * (sqrt(dsSq) + sqrt(deSq))
            val score = baseScore + 0.35f * endErr + 0.30f * covErr + 0.25f * lErr

            if (score < worst) {
                var insertAt = if (bestCount < maxResults) bestCount++ else maxResults - 1
                while (insertAt > 0 && score < bestScores[insertAt - 1]) {
                    bestScores[insertAt] = bestScores[insertAt - 1]
                    bestWords[insertAt] = bestWords[insertAt - 1]
                    insertAt--
                }
                bestScores[insertAt] = score
                bestWords[insertAt] = tpl.display
            }
        }

        val out = ArrayList<String>(bestCount)
        for (i in 0 until bestCount) {
            bestWords[i]?.let { out.add(it) }
        }
        return out
    }

    fun prefixSuggestions(prefix: String, maxResults: Int = 4): List<String> {
        val low = sanitizePathKey(prefix)
        if (low.isEmpty()) return emptyList()
        val list = templates
        val out = ArrayList<String>(maxResults)
        for (i in list.indices) {
            val tpl = list[i]
            if (tpl.lowerPath.startsWith(low)) {
                out.add(tpl.display)
                if (out.size >= maxResults) break
            }
        }
        return out
    }

    private fun sanitizePathKey(word: String): String {
        val sb = StringBuilder(word.length)
        for (ch in word) {
            val low = ch.lowercaseChar()
            if (low in 'a'..'z') sb.append(low)
        }
        return sb.toString()
    }

    private fun buildTemplate(display: String, rank: Int): WordTemplate? {
        val lowerPath = sanitizePathKey(display)
        if (lowerPath.length < 2) return null

        val tmpX = FloatArray(lowerPath.length)
        val tmpY = FloatArray(lowerPath.length)
        var n = 0
        for (ch in lowerPath) {
            val pos = GlideHiveLayout.unitPos[ch] ?: return null
            if (n == 0 || tmpX[n - 1] != pos.first || tmpY[n - 1] != pos.second) {
                tmpX[n] = pos.first
                tmpY[n] = pos.second
                n++
            }
        }
        if (n == 0) return null

        val rawX = tmpX.copyOf(n)
        val rawY = tmpY.copyOf(n)
        val resX = FloatArray(N_PTS)
        val resY = FloatArray(N_PTS)
        resample(rawX, rawY, n, resX, resY)

        var wLen = 0f
        for (i in 1 until n) {
            wLen += hypot(rawX[i] - rawX[i - 1], rawY[i] - rawY[i - 1])
        }

        return WordTemplate(
            display = display,
            lowerPath = lowerPath,
            sx = rawX[0],
            sy = rawY[0],
            ex = rawX[n - 1],
            ey = rawY[n - 1],
            rawX = rawX,
            rawY = rawY,
            resX = resX,
            resY = resY,
            wLen = wLen,
            freqPen = 0.032f * ln((rank + 1).toFloat())
        )
    }

    private fun resample(srcX: FloatArray, srcY: FloatArray, count: Int, dstX: FloatArray, dstY: FloatArray) {
        if (count <= 1) {
            val x0 = if (count == 1) srcX[0] else 0f
            val y0 = if (count == 1) srcY[0] else 0f
            for (i in 0 until N_PTS) {
                dstX[i] = x0
                dstY[i] = y0
            }
            return
        }
        val dists = FloatArray(count)
        for (i in 1 until count) {
            dists[i] = dists[i - 1] + hypot(srcX[i] - srcX[i - 1], srcY[i] - srcY[i - 1])
        }
        val total = dists[count - 1]
        if (total < 1e-5f) {
            for (i in 0 until N_PTS) {
                dstX[i] = srcX[0]
                dstY[i] = srcY[0]
            }
            return
        }
        var j = 0
        for (k in 0 until N_PTS) {
            val target = total * k / (N_PTS - 1)
            while (j < count - 2 && dists[j + 1] < target) j++
            val seg = dists[j + 1] - dists[j]
            val t = if (seg > 1e-5f) (target - dists[j]) / seg else 0f
            dstX[k] = srcX[j] + t * (srcX[j + 1] - srcX[j])
            dstY[k] = srcY[j] + t * (srcY[j + 1] - srcY[j])
        }
    }

    companion object {
        private const val N_PTS = 16
    }
}
