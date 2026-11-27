package heading.ai.ztra.automation.skills

data class ParsedSkillStep(
    val order: Int,
    val title: String,
    val toolId: String,
    val argsSummary: String,
    val verificationRule: String
)

data class ParsedSkillDocument(
    val slug: String,
    val name: String,
    val description: String,
    val author: String,
    val version: Int,
    val category: String,
    val requiredTools: List<String>,
    val requiredPermissions: List<String>,
    val dependencies: List<String>,
    val compatibility: String,
    val steps: List<ParsedSkillStep>,
    val rawMarkdown: String
)

data class SkillValidationResult(
    val valid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val parsed: ParsedSkillDocument? = null
)

data class SkillExecutionStepReport(
    val stepOrder: Int,
    val toolId: String,
    val status: String, // VERIFIED_PASS, PERMISSION_DENIED, BLOCKED, FAILED
    val outputSummary: String
)

data class SkillExecutionReport(
    val skillSlug: String,
    val skillName: String,
    val status: String, // COMPLETED, BLOCKED, FAILED
    val stepReports: List<SkillExecutionStepReport>,
    val summary: String,
    val executedAtMs: Long = System.currentTimeMillis()
)
