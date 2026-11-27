package heading.ai.ztra.automation.skills

import heading.ai.ztra.automation.tools.HeadingToolRegistry
import java.util.Locale

/**
 * Strict Markdown SKILL.md parser, canonical serializer, and security validator.
 * Rejects arbitrary shell blocks/commands and allows only HEADING's allowlisted tool registry.
 */
object SkillParser {

    private val blockedShellPatterns = listOf(
        Regex("(?i)\\brm\\s+-rf\\b"),
        Regex("(?i)\\bchmod\\s+\\+x\\b"),
        Regex("(?i)\\bcurl\\b.*\\|\\s*(?:sh|bash)\\b"),
        Regex("(?i)\\bwget\\b.*\\|\\s*(?:sh|bash)\\b"),
        Regex("(?i)\\bsu\\s+-c\\b"),
        Regex("(?i)<script\\b"),
        Regex("(?i)javascript:")
    )

    fun parseAndValidate(rawMarkdown: String, fallbackSlug: String = "custom-skill"): SkillValidationResult {
        val trimmed = rawMarkdown.trim()
        if (trimmed.isBlank()) {
            return SkillValidationResult(false, errors = listOf("SKILL.md content cannot be empty."))
        }

        for (pattern in blockedShellPatterns) {
            if (pattern.containsMatchIn(trimmed)) {
                return SkillValidationResult(
                    valid = false,
                    errors = listOf("Blocked unsafe instruction matching sandbox security rule: ${pattern.pattern}")
                )
            }
        }

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        var frontmatter = emptyMap<String, String>()
        var body = trimmed
        if (trimmed.startsWith("---")) {
            val endIdx = trimmed.indexOf("\n---", startIndex = 3)
            if (endIdx > 3) {
                val fmBlock = trimmed.substring(3, endIdx).trim()
                frontmatter = parseFrontmatter(fmBlock)
                body = trimmed.substring(endIdx + 4).trim()
            } else {
                errors.add("Malformed YAML frontmatter: missing closing '---'.")
            }
        }

        val headingTitle = Regex("(?m)^#\\s+(.+)$").find(body)?.groupValues?.get(1)?.trim()
        val name = frontmatter["name"]?.takeIf { it.isNotBlank() } ?: headingTitle.orEmpty()
        if (name.isBlank()) {
            errors.add("Skill must declare a 'name' in frontmatter or '# Title' heading.")
        }

        val slug = sanitizeSlug(frontmatter["slug"]?.takeIf { it.isNotBlank() } ?: name.ifBlank { fallbackSlug })
        val description = frontmatter["description"]?.takeIf { it.isNotBlank() }
            ?: body.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("-") && !it.startsWith("*") }?.trim().orEmpty()
        if (description.isBlank()) {
            warnings.add("Missing concise skill description; recommended in frontmatter.")
        }

        val author = frontmatter["author"]?.ifBlank { "User" } ?: "User"
        val version = frontmatter["version"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val category = frontmatter["category"]?.ifBlank { "Automation" } ?: "Automation"
        val compatibility = frontmatter["compatibility"]?.ifBlank { "Offline & Online" } ?: "Offline & Online"
        val declaredTools = parseCsvList(frontmatter["tools"] ?: frontmatter["required_tools"].orEmpty())
        val requiredPermissions = parseCsvList(frontmatter["permissions"] ?: frontmatter["required_permissions"].orEmpty())
        val dependencies = parseCsvList(frontmatter["dependencies"].orEmpty())

        // Extract steps matching: `1. [tool_id] Step title — Verify: ...` OR `- [tool_id] Step title`
        val steps = mutableListOf<ParsedSkillStep>()
        val stepRegex = Regex("^(?:\\d+\\.|[-*])\\s*\\[([a-zA-Z0-9_]+)]\\s*(.+)$")
        body.lineSequence().forEach { line ->
            val match = stepRegex.find(line.trim())
            if (match != null) {
                val toolId = match.groupValues[1].trim()
                val rest = match.groupValues[2].trim()
                val parts = rest.split("Verify:", ignoreCase = true, limit = 2)
                val titleAndArgs = parts[0].trim().trimEnd('-', '—', '|').trim()
                val verifyRule = if (parts.size > 1) parts[1].trim() else "Check non-error tool output"
                steps.add(
                    ParsedSkillStep(
                        order = steps.size + 1,
                        title = titleAndArgs,
                        toolId = toolId,
                        argsSummary = titleAndArgs,
                        verificationRule = verifyRule
                    )
                )
            }
        }

        val validRegistryIds = HeadingToolRegistry.getAllTools().map { it.toolId }.toSet()
        val combinedTools = (declaredTools + steps.map { it.toolId }).distinct()
        if (steps.isEmpty()) {
            errors.add("Skill must include at least one ordered tool step formatted like '1. [tool_id] Step description — Verify: expected outcome'.")
        }
        val unknownTools = combinedTools.filterNot { it in validRegistryIds }
        if (unknownTools.isNotEmpty()) {
            errors.add("Unknown or non-allowlisted tool(s): ${unknownTools.joinToString(", ")}")
        }

        val doc = ParsedSkillDocument(
            slug = slug,
            name = name.ifBlank { slug },
            description = description.ifBlank { "Custom verified HEADING workflow" },
            author = author,
            version = version,
            category = category,
            requiredTools = combinedTools,
            requiredPermissions = requiredPermissions,
            dependencies = dependencies,
            compatibility = compatibility,
            steps = steps,
            rawMarkdown = trimmed
        )

        return SkillValidationResult(
            valid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            parsed = doc
        )
    }

    fun formatCanonicalMarkdown(
        name: String,
        description: String,
        author: String = "User",
        version: Int = 1,
        category: String = "Automation",
        tools: List<String>,
        permissions: List<String>,
        compatibility: String = "Offline & Online",
        steps: List<Pair<String, String>>
    ): String = buildString {
        appendLine("---")
        appendLine("name: $name")
        appendLine("slug: ${sanitizeSlug(name)}")
        appendLine("description: $description")
        appendLine("author: $author")
        appendLine("version: $version")
        appendLine("category: $category")
        appendLine("tools: ${tools.joinToString(", ")}")
        appendLine("permissions: ${permissions.joinToString(", ")}")
        appendLine("compatibility: $compatibility")
        appendLine("---")
        appendLine()
        appendLine("# $name")
        appendLine()
        appendLine(description)
        appendLine()
        appendLine("## Steps")
        steps.forEachIndexed { idx, (toolId, desc) ->
            appendLine("${idx + 1}. [$toolId] $desc — Verify: confirm non-error result")
        }
    }

    fun sanitizeSlug(input: String): String {
        val base = input.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return if (base.isBlank()) "skill-${System.currentTimeMillis() % 10000}" else base.take(64)
    }

    private fun parseFrontmatter(block: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        block.lineSequence().forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEach
            val idx = clean.indexOf(':')
            if (idx > 0) {
                val k = clean.substring(0, idx).trim().lowercase(Locale.ROOT)
                val v = clean.substring(idx + 1).trim().trim('"', '\'')
                map[k] = v
            }
        }
        return map
    }

    private fun parseCsvList(raw: String): List<String> =
        raw.trim().removePrefix("[").removeSuffix("]")
            .split(',')
            .map { it.trim().trim('"', '\'') }
            .filter { it.isNotBlank() }
}
