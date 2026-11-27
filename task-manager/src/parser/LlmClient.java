package parser;

/**
 * STAND-IN for the instructor's scaffold. Replace with the instructor's version and
 * adjust the calls if its method differs.
 */
public interface LlmClient {
    /** Sends a prompt and returns the model's text reply. Throws if the call fails or times out. */
    String complete(String prompt) throws Exception;
}
