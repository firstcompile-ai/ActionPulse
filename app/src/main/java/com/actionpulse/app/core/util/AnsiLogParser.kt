package com.actionpulse.app.core.util

enum class LogLineKind {
    NORMAL,
    ERROR,
    WARNING,
    COMMAND,
    GROUP_START,
    GROUP_END,
    SUCCESS
}

data class ParsedLogLine(
    val lineNumber: Int,
    val timestamp: String?,
    val text: String,
    val kind: LogLineKind,
    val groupId: Int? = null,
    val groupTitle: String? = null
)

object AnsiLogParser {
    private val ANSI_REGEX = Regex("""\u001B\[[0-9;]*[A-Za-z]""")
    private val TIMESTAMP_REGEX = Regex("""^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d+Z)\s?(.*)$""")

    fun stripAnsi(input: String): String = ANSI_REGEX.replace(input, "")

    fun parse(rawLog: String): List<ParsedLogLine> {
        if (rawLog.isBlank()) return emptyList()
        val lines = rawLog.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val result = ArrayList<ParsedLogLine>(lines.size)
        val groupStack = ArrayDeque<Int>()
        var nextGroupId = 1

        lines.forEachIndexed { idx, raw ->
            val tsMatch = TIMESTAMP_REGEX.matchEntire(raw)
            val timestamp = tsMatch?.groupValues?.get(1)?.substringAfter('T')?.take(8)
            val withoutTs = tsMatch?.groupValues?.get(2) ?: raw
            val cleaned = stripAnsi(withoutTs)

            when {
                cleaned.startsWith("##[group]") -> {
                    val title = cleaned.removePrefix("##[group]").trim().ifEmpty { "Group" }
                    val gid = nextGroupId++
                    groupStack.addLast(gid)
                    result.add(
                        ParsedLogLine(
                            lineNumber = idx + 1,
                            timestamp = timestamp,
                            text = title,
                            kind = LogLineKind.GROUP_START,
                            groupId = gid,
                            groupTitle = title
                        )
                    )
                }

                cleaned.startsWith("##[endgroup]") -> {
                    val gid = if (groupStack.isNotEmpty()) groupStack.removeLast() else null
                    result.add(
                        ParsedLogLine(
                            lineNumber = idx + 1,
                            timestamp = timestamp,
                            text = "",
                            kind = LogLineKind.GROUP_END,
                            groupId = gid
                        )
                    )
                }

                else -> {
                    val activeGroup = groupStack.lastOrNull()
                    val kind = classifyLine(cleaned)
                    val displayText = when {
                        cleaned.startsWith("##[error]") -> cleaned.removePrefix("##[error]").trimStart()
                        cleaned.startsWith("##[warning]") -> cleaned.removePrefix("##[warning]").trimStart()
                        cleaned.startsWith("##[command]") -> cleaned.removePrefix("##[command]").trimStart()
                        else -> cleaned
                    }
                    result.add(
                        ParsedLogLine(
                            lineNumber = idx + 1,
                            timestamp = timestamp,
                            text = displayText,
                            kind = kind,
                            groupId = activeGroup
                        )
                    )
                }
            }
        }
        return result
    }

    private fun classifyLine(line: String): LogLineKind {
        val lower = line.lowercase()
        return when {
            line.startsWith("##[error]") ||
                line.startsWith("e: ") ||
                line.startsWith("FAILURE:") ||
                line.contains("BUILD FAILED") ||
                line.contains("ERROR:") ||
                line.contains("Exception in thread") -> LogLineKind.ERROR

            line.startsWith("##[warning]") ||
                line.startsWith("w: ") ||
                lower.startsWith("warning:") -> LogLineKind.WARNING

            line.startsWith("##[command]") -> LogLineKind.COMMAND

            line.contains("BUILD SUCCESSFUL") ||
                line.contains("PASSED") -> LogLineKind.SUCCESS

            else -> LogLineKind.NORMAL
        }
    }
}
