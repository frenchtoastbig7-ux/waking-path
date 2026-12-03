package com.sovereignedge.wakingpath.data

/**
 * A page's text split into the parts the step-by-step play mode shows one at a time. The built-in walkthroughs follow
 * one shape (an optional "How you get here" line, a numbered list of what to do, then "Where players get stuck" and
 * "Missable" paragraphs); anything that does not fit ends up in [other] so no text is ever dropped.
 */
data class Walkthrough(
    val start: String,
    val steps: List<String>,
    val stuck: String,
    val missable: String,
    val other: String,
) {
    companion object {
        private val STEP = Regex("""^\s*(\d{1,2})[.)]\s+(.*)$""")
        private val LABEL = Regex("""^\*\*([^*]+?):?\*\*:?\s*(.*)$""")

        fun parse(body: String): Walkthrough {
            var start = ""
            var stuck = ""
            var missable = ""
            val steps = mutableListOf<String>()
            val other = mutableListOf<String>()
            var inSources = false
            // Which paragraph a continuation line (one with no label of its own) belongs to.
            var target = "other"
            for (raw in body.lines()) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                if (line.startsWith("#")) {
                    inSources = line.trimStart('#', ' ').startsWith("Sources", ignoreCase = true)
                    if (!inSources) other += line
                    continue
                }
                if (inSources) continue
                val step = STEP.find(line)
                if (step != null) {
                    steps += step.groupValues[2]
                    target = "step"
                    continue
                }
                val label = LABEL.find(line)
                val name = label?.groupValues?.get(1)?.lowercase().orEmpty()
                val rest = label?.groupValues?.get(2).orEmpty()
                when {
                    name.startsWith("where it starts") || name.startsWith("how you get here") -> { start = rest; target = "start" }
                    name.startsWith("objectives") || name.startsWith("what's here") || name.startsWith("what’s here") || name.startsWith("steps") -> target = "step"
                    name.startsWith("where players get stuck") -> { stuck = rest; target = "stuck" }
                    name.startsWith("missable") -> { missable = rest; target = "missable" }
                    // A standalone italic line is a footnote (such as the cross-check notice), not part of a paragraph.
                    label == null && line.startsWith("*") -> other += line
                    target == "stuck" -> stuck = "$stuck $line".trim()
                    target == "missable" -> missable = "$missable $line".trim()
                    target == "start" -> start = "$start $line".trim()
                    // A wrapped line under a numbered step belongs to that step.
                    target == "step" && steps.isNotEmpty() && label == null -> steps[steps.lastIndex] = steps.last() + " " + line
                    else -> other += line
                }
            }
            return Walkthrough(start, steps, stuck, missable, other.joinToString("\n\n"))
        }
    }
}
