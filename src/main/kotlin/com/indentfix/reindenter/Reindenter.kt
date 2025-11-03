package com.indentfix.reindenter

class Reindenter {
    data class ReindentOptions(
        val indentSize: Int,
        val useTabs: Boolean
    )

    fun reindentText(text: String, languageId: String, options: ReindentOptions): String {
        // Conservative heuristic reindenter.
        // - Normalises line endings to \n
        // - Converts leading tabs/spaces according to options
        // - For brace languages, track { } to set indent level
        // - For Python-like languages, increase indent after lines ending with ':'

        val lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val indentUnit = if (options.useTabs) "\t" else " ".repeat(options.indentSize)

        val braceLangs = setOf(
            "js", "javascript", "ts", "typescript", "java", "c", "cpp", "csharp", "css", "json", "html", "xml"
        )
        val pyLike = setOf("python", "py")

        var indentLevel = 0
        var inMultilineString = false

        val out = mutableListOf<String>()

        for (i in lines.indices) {
            val raw = lines[i]
            val trimmed = raw.trim()

            // Skip empty lines
            if (trimmed.isEmpty()) {
                out.add("")
                continue
            }

            // Very naive detection of multiline string start/stop
            if (languageId == "python" || languageId == "py") {
                val triple = raw.count { char -> char == '"' || char == '\'' }
                if (triple >= 3) {
                    val tripleQuotes = raw.filter { it == '"' || it == '\'' }
                    // Simple heuristic: if we have triple quotes, toggle multiline state
                    if (tripleQuotes.length >= 3) {
                        val quoteMatches = raw.matches(Regex(".*\"\"\".*")) || raw.matches(Regex(".*'''.*"))
                        if (quoteMatches) {
                            inMultilineString = !inMultilineString
                        }
                    }
                }
            } else if (braceLangs.contains(languageId)) {
                // For JS/TS template literals, detect backticks
                val backticks = raw.count { it == '`' }
                if (backticks % 2 == 1) {
                    inMultilineString = !inMultilineString
                }
            }

            if (inMultilineString) {
                out.add(raw)
                continue
            }

            if (braceLangs.contains(languageId)) {
                // Count closing braces at start to dedent before line
                val leadingClose = raw.trimStart().startsWith("}")
                if (leadingClose && indentLevel > 0) {
                    indentLevel = maxOf(0, indentLevel - 1)
                }

                val newLine = indentUnit.repeat(indentLevel) + raw.trimStart()
                out.add(newLine)

                // Adjust indent level for any opening/closing braces in the line
                val opens = raw.count { it == '{' }
                val closes = raw.count { it == '}' }
                indentLevel += maxOf(0, opens - closes)
                if (indentLevel < 0) indentLevel = 0
                continue
            }

            if (pyLike.contains(languageId)) {
                val lastOut = if (out.isNotEmpty()) out[out.size - 1] else null
                val prevEndedWithColon = lastOut?.trimEnd()?.endsWith(":") ?: false

                if (prevEndedWithColon) {
                    // Increase indent for current line
                    val newLine = indentUnit.repeat(indentLevel + 1) + raw.trimStart()
                    out.add(newLine)
                    indentLevel += 1
                } else {
                    // Check if current line should dedent
                    val dedentKeywords = setOf("return", "pass", "break", "continue", "raise", "yield")
                    val shouldDedent = dedentKeywords.any { trimmed.startsWith(it) } && indentLevel > 0
                    
                    if (shouldDedent && indentLevel > 0) {
                        indentLevel = maxOf(0, indentLevel - 1)
                    }
                    
                    val newLine = indentUnit.repeat(indentLevel) + raw.trimStart()
                    out.add(newLine)
                }

                // If this line ends with ':', next line will be indented (handled above)
                if (trimmed.endsWith(":") && !trimmed.endsWith("::")) {
                    // Next line will be handled in next iteration
                }
                continue
            }

            // Default: normalise leading whitespace
            val newLine = indentUnit.repeat(indentLevel) + raw.trimStart()
            out.add(newLine)
        }

        return out.joinToString("\n")
    }
}

