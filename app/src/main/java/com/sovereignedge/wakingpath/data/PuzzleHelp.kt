package com.sovereignedge.wakingpath.data

/**
 * A puzzle page split into the help it gives one tap at a time: where the puzzle is, a nudge, a hint and the
 * answer (the research format's PUZZLE layout). [rest] is anything after the answer, such as the sources list.
 */
data class PuzzleHelp(val where: String, val nudge: String, val hint: String, val answer: String, val rest: String) {
    val steps get() = listOf("Nudge" to nudge, "Hint" to hint, "Answer" to answer).filter { it.second.isNotBlank() }

    companion object {
        private val LABEL = Regex("""(?m)^\*\*(Where|Nudge|Hint|Answer):\*\*\s*""")

        /** Null when the body is not laid out as a puzzle (no answer section), so the page shows as plain text. */
        fun parse(body: String): PuzzleHelp? {
            val marks = LABEL.findAll(body).toList()
            if (marks.none { it.groupValues[1] == "Answer" }) return null
            val parts = HashMap<String, String>()
            marks.forEachIndexed { i, m ->
                val end = marks.getOrNull(i + 1)?.range?.first ?: body.length
                parts[m.groupValues[1]] = body.substring(m.range.last + 1, end).trim()
            }
            // Whatever follows the answer's first blank-line-separated block that starts a heading belongs to the page.
            val answer = parts["Answer"].orEmpty()
            val split = answer.indexOf("\n\n### ").takeIf { it >= 0 } ?: answer.indexOf("\n\n*Not yet").takeIf { it >= 0 }
            val (ans, rest) = if (split != null) answer.substring(0, split).trim() to answer.substring(split).trim() else answer to ""
            return PuzzleHelp(parts["Where"].orEmpty(), parts["Nudge"].orEmpty(), parts["Hint"].orEmpty(), ans, rest)
        }
    }
}
