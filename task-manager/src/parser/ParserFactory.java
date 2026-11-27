package parser;

/** Factory that picks which parser and breakdown strategy to use. */
public final class ParserFactory {
    private static final String DEFAULT_MODEL = "claude-haiku-5-5";

    private ParserFactory() { }

    /** Returns a real client if LLM_API_KEY is set, otherwise null. */
    public static LlmClient clientFromEnvironment() {
        String key = System.getenv("LLM_API_KEY");
        if (key == null || key.isBlank()) return null;
        String model = System.getenv("LLM_MODEL");
        return new HttpLlmClient(key.trim(), model == null || model.isBlank() ? DEFAULT_MODEL : model.trim());
    }

    /**
     * @param client      the LLM client, or null when there is no key
     * @param useOffline  with no client: true for the rule-based version, false to answer 503
     */
    public static TaskParser createTaskParser(LlmClient client, boolean useOffline) {
        if (client != null) return new LlmTaskParser(client);
        return useOffline ? new RuleBasedTaskParser() : new UnavailableTaskParser();
    }

    public static BreakdownStrategy createBreakdownStrategy(LlmClient client, boolean useOffline) {
        if (client != null) return new LlmBreakdownStrategy(client);
        return useOffline ? new RuleBasedBreakdownStrategy() : new UnavailableBreakdownStrategy();
    }
}
