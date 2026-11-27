package heading.ai.ztra.brand

/**
 * Product identity contract separating HEADING AI and JARVIS while sharing the
 * same underlying Kotlin/Compose core architecture.
 */
data class BrandIdentityConfig(
    val productId: String,
    val displayName: String,
    val shortTitle: String,
    val hubTitle: String,
    val subtitle: String,
    val wakePhrase: String,
    val developerName: String,
    val developerRole: String,
    val applicationId: String
)

object HeadingBrandIdentity {
    val HEADING_AI = BrandIdentityConfig(
        productId = "heading",
        displayName = "HEADING AI",
        shortTitle = "HEADING",
        hubTitle = "HEADING HUB",
        subtitle = "AI Control Center",
        wakePhrase = "Hey HEADING",
        developerName = "Veer Prajapati",
        developerRole = "Vibe Coder | AI App Builder",
        applicationId = "ai.heading.assistant"
    )

    val JARVIS = BrandIdentityConfig(
        productId = "jarvis",
        displayName = "JARVIS",
        shortTitle = "JARVIS",
        hubTitle = "JARVIS HUB",
        subtitle = "AI Control Center",
        wakePhrase = "Hey JARVIS",
        developerName = "Veer Prajapati",
        developerRole = "Vibe Coder | AI App Builder",
        applicationId = "ai.jarvis.assistant"
    )

    val active: BrandIdentityConfig = HEADING_AI
}
