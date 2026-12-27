package com.actionpulse.app.core.util

enum class DispatchInputType {
    STRING,
    BOOLEAN,
    CHOICE,
    NUMBER,
    ENVIRONMENT
}

data class DispatchInputSpec(
    val name: String,
    val description: String = "",
    val required: Boolean = false,
    val defaultValue: String = "",
    val type: DispatchInputType = DispatchInputType.STRING,
    val options: List<String> = emptyList()
)

object WorkflowYamlParser {
    fun parseDispatchInputs(yaml: String): List<DispatchInputSpec> {
        if (yaml.isBlank()) return emptyList()
        val lines = yaml.replace("\r\n", "\n").split('\n')

        var inOnBlock = false
        var onIndent = -1
        var inDispatchBlock = false
        var dispatchIndent = -1
        var inInputsBlock = false
        var inputsIndent = -1

        var currentName: String? = null
        var currentIndent = -1
        var description = ""
        var required = false
        var defaultValue = ""
        var type = DispatchInputType.STRING
        var options = mutableListOf<String>()
        var inOptionsList = false
        var optionsIndent = -1

        val results = mutableListOf<DispatchInputSpec>()

        fun flushCurrent() {
            val name = currentName ?: return
            results.add(
                DispatchInputSpec(
                    name = name,
                    description = description.unquoteYaml(),
                    required = required,
                    defaultValue = defaultValue.unquoteYaml(),
                    type = type,
                    options = options.map { it.unquoteYaml() }
                )
            )
            currentName = null
            description = ""
            required = false
            defaultValue = ""
            type = DispatchInputType.STRING
            options = mutableListOf()
            inOptionsList = false
            optionsIndent = -1
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val indent = rawLine.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)

            if (!inOnBlock) {
                if (trimmed == "on:" || trimmed.startsWith("on:")) {
                    inOnBlock = true
                    onIndent = indent
                }
                continue
            }

            if (indent <= onIndent && trimmed != "on:") {
                flushCurrent()
                break
            }

            if (!inDispatchBlock) {
                if (trimmed == "workflow_dispatch:" || trimmed.startsWith("workflow_dispatch:")) {
                    inDispatchBlock = true
                    dispatchIndent = indent
                }
                continue
            }

            if (indent <= dispatchIndent) {
                flushCurrent()
                inDispatchBlock = false
                inInputsBlock = false
                continue
            }

            if (!inInputsBlock) {
                if (trimmed == "inputs:" || trimmed.startsWith("inputs:")) {
                    inInputsBlock = true
                    inputsIndent = indent
                }
                continue
            }

            if (indent <= inputsIndent) {
                flushCurrent()
                inInputsBlock = false
                continue
            }

            if (inOptionsList) {
                if (indent > optionsIndent && trimmed.startsWith("- ")) {
                    options.add(trimmed.removePrefix("- ").trim())
                    continue
                } else if (trimmed.startsWith("- ") && indent == optionsIndent) {
                    options.add(trimmed.removePrefix("- ").trim())
                    continue
                } else {
                    inOptionsList = false
                }
            }

            val isKeyValue = trimmed.contains(':')
            if (currentName == null || indent == currentIndent) {
                if (isKeyValue) {
                    flushCurrent()
                    val key = trimmed.substringBefore(':').trim()
                    if (key.isNotEmpty() && !key.startsWith("-")) {
                        currentName = key
                        currentIndent = indent
                    }
                }
                continue
            }

            if (indent > currentIndent && isKeyValue) {
                val key = trimmed.substringBefore(':').trim()
                val value = trimmed.substringAfter(':', "").trim()
                when (key) {
                    "description" -> description = value
                    "required" -> required = value.equals("true", ignoreCase = true)
                    "default" -> defaultValue = value
                    "type" -> type = when (value.lowercase()) {
                        "boolean" -> DispatchInputType.BOOLEAN
                        "choice" -> DispatchInputType.CHOICE
                        "number" -> DispatchInputType.NUMBER
                        "environment" -> DispatchInputType.ENVIRONMENT
                        else -> DispatchInputType.STRING
                    }
                    "options" -> {
                        inOptionsList = true
                        optionsIndent = indent
                        if (value.startsWith("[") && value.endsWith("]")) {
                            options.addAll(
                                value.removeSurrounding("[", "]")
                                    .split(',')
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                            )
                            inOptionsList = false
                        }
                    }
                }
            }
        }
        flushCurrent()
        return results
    }

    fun supportsManualDispatch(yaml: String): Boolean {
        return Regex("""^\s*workflow_dispatch\s*:""", RegexOption.MULTILINE).containsMatchIn(yaml) ||
            Regex("""on\s*:\s*\[[^\]]*workflow_dispatch[^\]]*]""").containsMatchIn(yaml)
    }

    private fun String.unquoteYaml(): String {
        val t = trim()
        return when {
            t.length >= 2 && t.startsWith("\"") && t.endsWith("\"") -> t.substring(1, t.length - 1)
            t.length >= 2 && t.startsWith("'") && t.endsWith("'") -> t.substring(1, t.length - 1)
            else -> t
        }
    }
}
