package im.voai.twinkeys

/** A tap can mean any letter on the key. Holding it gives an exact character. */
class Thai24(private val words: Words) : Engine {
    companion object {
        // The popup starts at the lower left and goes counterclockwise.
        val groups = listOf(
            "ๅ/", "-ภ", "ถุ", "ึค", "ตจ", "ขช",
            "ๆไ", "ำพ", "ะั", "ีร", "นย", "บล",
            "ฟห", "กด", "เ้", "่า", "สว", "งฃ",
            "ผ", "ปแ", "อิ", "ืท", "มใ", "ฝ",
        ).map { pair -> pair + pair.reversed().map { Lang.TH.shifted!!.getValue(it) }.joinToString("") }

        // a..x are the 24 keys. Uppercase means a tap on the right half.
        private fun options(c: Char) = groups.getOrNull(c.lowercaseChar() - 'a') ?: c.toString()
        fun literal(raw: String) = String(CharArray(raw.length) { i ->
            val c = raw[i]; val group = options(c)
            group[if (c.isUpperCase() && group.length == 4) 1 else 0]
        })
    }

    override fun find(raw: String): List<Cand> {
        if (raw.isEmpty()) return emptyList()
        val tapped = literal(raw)
        val matches = words.matching(raw.map(::options), tapped)
        if (matches.isEmpty() && raw.length > 1) return emptyList()
        val shown = if (raw.length == 1) tapped else matches.first().take(raw.length)
        return (listOf(shown) + matches + tapped).distinct().map { Cand(it, raw.length) }
    }
}
