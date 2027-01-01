package im.voai.twinkeys

import kotlin.math.abs
import kotlin.math.hypot

/** Works out which word a finger drew over the letters, by comparing its line with the line each word would make. */
object Swipe {
    private const val N = 36

    /** [line] and [keys] use the same units. [key] is the distance between two neighbouring keys. */
    fun guess(words: Words, line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float, count: Int): List<String> {
        if (line.size < 2) return emptyList()
        val long = length(line, line.size); val drawn = FloatArray(N * 2); spread(line, line.size, long, drawn)
        fun near(p: FloatArray) = keys.filter { hypot(it.value[0] - p[0], it.value[1] - p[1]) < key * 1.35f }.keys
        val first = near(line.first()); val last = near(line.last())
        val path = ArrayList<FloatArray>(); val made = FloatArray(N * 2)
        val best = ArrayList<Pair<Int, Float>>()
        for (i in 0 until words.size) {
            val f = words.weight(i); if (f < 20) continue
            val w = words.key(i); if (w.length < 2) continue
            if (words.plain(w[0]) !in first && w[0] !in first) continue
            val z = w[w.length - 1]; if (words.plain(z) !in last && z !in last) continue
            path.clear(); var ok = true
            for (c in w) {
                if (c == '\'' || c == '-') continue
                val p = keys[c] ?: keys[words.plain(c)]; if (p == null) { ok = false; break }
                if (path.isEmpty() || path.last() !== p) path += p
            }
            if (!ok) continue
            val l = length(path, path.size)
            // Fingers cut corners, so a drawn line is often a little short.
            if (abs(l - long) > key * 1.6f + maxOf(l, long) * .3f) continue
            spread(path, path.size, l, made)
            var sum = 0f; var j = 0
            while (j < N) {
                val d = hypot(drawn[j * 2] - made[j * 2], drawn[j * 2 + 1] - made[j * 2 + 1]) / key
                sum += if (j < 3 || j >= N - 3) d * 1.6f else d
                j++
            }
            val score = sum / N * 100 + abs(l - long) / key * 5 - f * .28f
            if (best.size < count || score < best.last().second) { best += i to score; best.sortBy { it.second }; if (best.size > count) best.removeAt(count) }
        }
        return best.map { words.shownAt(it.first) }
    }

    private fun length(p: List<FloatArray>, n: Int): Float { var s = 0f; for (i in 1 until n) s += hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1]); return s }

    /** Puts [N] evenly spaced points along the line into [out]. */
    private fun spread(p: List<FloatArray>, n: Int, long: Float, out: FloatArray) {
        var i = 1; var done = 0f
        var part = if (n > 1) hypot(p[1][0] - p[0][0], p[1][1] - p[0][1]) else 0f
        for (k in 0 until N) {
            val want = long * k / (N - 1)
            while (i < n - 1 && done + part < want) { done += part; i++; part = hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1]) }
            if (n < 2) { out[k * 2] = p[0][0]; out[k * 2 + 1] = p[0][1]; continue }
            val t = if (part > 0) ((want - done) / part).coerceIn(0f, 1f) else 0f
            out[k * 2] = p[i - 1][0] + (p[i][0] - p[i - 1][0]) * t; out[k * 2 + 1] = p[i - 1][1] + (p[i][1] - p[i - 1][1]) * t
        }
    }
}
