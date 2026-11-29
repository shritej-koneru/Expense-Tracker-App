package fm.mrc.expensetracker.ai

/**
 * The services a key can belong to. Addresses are fixed on purpose: a key is only ever sent
 * to its own provider.
 *
 * [preferred] ranks the provider's live model list. [fallbacks] are basic models to try when
 * nothing preferred works. Every choice is verified with a real request before it is used, so
 * an out-of-date name here is skipped rather than breaking anything.
 */
enum class AiProvider(
    val label: String,
    val baseUrl: String,
    val preferred: List<String>,
    val fallbacks: List<String>
) {
    NVIDIA(
        "NVIDIA",
        "https://integrate.api.nvidia.com/v1",
        listOf(
            "nemotron-3[.\\d]*-lightning", "nemotron-3[.\\d]*-ultra", "minimax.*flash",
            "mistral-large", "llama-3\\.3-70b-instruct", "nemotron.*super", "llama.*instruct"
        ),
        listOf("nvidia/nemotron-3.5-lightning-30b-a3b", "meta/llama-3.1-8b-instruct")
    ),
    ANTHROPIC(
        "Claude (Anthropic)",
        "https://api.anthropic.com/v1",
        listOf("^claude-opus-5-5$", "^claude-sonnet-5-5$", "^claude-haiku-5-5$"),
        listOf("claude-haiku-5-5", "claude-haiku-4-5")
    ),
    OPENAI(
        "OpenAI",
        "https://api.openai.com/v1",
        listOf("^gpt-[\\d.]+-mini$", "^gpt-[\\d.]+o-mini$", "^gpt-[\\d.]+$"),
        listOf("gpt-4o-mini")
    ),
    GEMINI(
        "Google Gemini",
        "https://generativelanguage.googleapis.com/v1beta/openai",
        listOf("^gemini-[\\d.]+-flash$", "^gemini-flash-latest$", "^gemini-[\\d.]+-flash-lite$"),
        listOf("gemini-2.5-flash", "gemini-flash-latest")
    ),
    OPENROUTER(
        "OpenRouter",
        "https://openrouter.ai/api/v1",
        listOf("^openai/gpt-[\\d.]+-mini$", "^google/gemini-[\\d.]+-flash$", "^openrouter/auto$"),
        listOf("openrouter/auto")
    ),
    GROQ(
        "Groq",
        "https://api.groq.com/openai/v1",
        listOf("llama-3\\.3-70b-versatile", "llama.*versatile", "llama.*instant"),
        listOf("llama-3.1-8b-instant")
    )
}

// Listed models that cannot hold a text conversation.
private val NOT_CHAT = Regex(
    "embed|whisper|tts|audio|speech|transcri|image|dall-e|sora|veo|imagen|video|realtime|" +
        "moderation|guard|safety|rerank|retriev|reward|parse|translate|ocr|detector|pii|clip|" +
        "calibration|cosmos|starcoder|omni|(^|[-_/])vl([-_/]|$)|-vlm",
    RegexOption.IGNORE_CASE
)

fun chatModels(listed: List<String>): List<String> =
    listed.filterNot { NOT_CHAT.containsMatchIn(it) }.sorted()

// Pads numbers so that "3.10" sorts after "3.9".
private fun versionKey(id: String) = Regex("\\d+").replace(id) { it.value.padStart(8, '0') }

/**
 * The models to try, best first: up to [perList] preferred ones that the provider lists
 * (newest first within a rule), followed by the basic fallbacks.
 */
fun candidates(provider: AiProvider, listed: List<String>, perList: Int = 4): List<String> {
    val chat = chatModels(listed)
    val ranked = provider.preferred.flatMap { rule ->
        val pattern = Regex(rule)
        // One per rule, so one broken family cannot use up every attempt.
        listOfNotNull(chat.filter { pattern.containsMatchIn(it) }.maxByOrNull(::versionKey))
    }
    return (ranked.distinct().take(perList) + provider.fallbacks).distinct()
}
