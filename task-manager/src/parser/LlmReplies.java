package parser;

/** Shared helpers for the LLM classes. Package-private on purpose. */
final class LlmReplies {
    private LlmReplies() { }

    static String ask(LlmClient client, String prompt) {
        String reply;
        try {
            reply = client.complete(prompt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new exception.BadGatewayException("The model call was interrupted");
        } catch (Exception e) {
            throw new exception.BadGatewayException("The model call failed or timed out");
        }
        if (reply == null || reply.isBlank()) {
            throw new exception.BadGatewayException("The model returned an empty reply");
        }
        return stripCodeFence(reply.trim());
    }

    /** Models often wrap answers in ``` fences even when told not to. */
    private static String stripCodeFence(String reply) {
        if (reply.startsWith("```") && reply.endsWith("```") && reply.length() >= 6) {
            int firstLineEnd = reply.indexOf('\n');
            if (firstLineEnd >= 0) {
                return reply.substring(firstLineEnd + 1, reply.length() - 3).trim();
            }
        }
        return reply;
    }
}
