package com.knowle.feature.course

internal object LessonChunker {
    fun split(text: String, maxChars: Int): List<Pair<Int, Int>> {
        require(maxChars > 0) { "maxChars must be positive" }
        if (text.isEmpty()) return emptyList()
        if (text.length <= maxChars) return listOf(0 to text.length)
        val result = mutableListOf<Pair<Int, Int>>()
        var start = 0
        while (start < text.length) {
            var end = (start + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val paragraph = text.lastIndexOf("\n\n", end)
                val sentence = text.lastIndexOf(". ", end)
                val boundary = maxOf(
                    paragraph.takeIf { it > start + maxChars / 2 } ?: -1,
                    sentence.takeIf { it > start + maxChars / 2 } ?: -1
                )
                if (boundary > start) end = boundary + if (boundary == paragraph) 2 else 1
            }
            if (end <= start) end = (start + maxChars).coerceAtMost(text.length)
            result += start to end
            start = end
        }
        return result
    }
}
