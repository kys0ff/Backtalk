package off.kys.backtalk.plugin.api

/**
 * Hard ceilings the engine enforces in Kotlin, because the Lua watchdog cannot interrupt a single
 * native call and LuaJ 3.0.1 exposes no per-runtime memory limit.
 */
data class ApiLimits(
    val maxRows: Int = 4000,
    val maxNodes: Int = 2000,
    val maxTextLength: Int = 64 * 1024,
    val maxStringCount: Int = 4096,
    val maxListLength: Int = 128,
    val maxActionsPerCard: Int = 6,
    val maxLayoutItems: Int = 1200,
    val maxOptionsPerPlugin: Int = 12,
    val maxOptionChoices: Int = 16,
    val maxOptionTextLength: Int = 64,
    val maxOptionNumber: Double = 1_000_000.0
) {
    companion object {
        const val DEFAULT_INSTRUCTION_BUDGET = 60_000_000L
        const val DEFAULT_DEADLINE_MILLIS = 3_000L
    }
}
