package app;

import java.net.http.HttpTimeoutException;
import parser.LlmClient;

/** Misbehaves on purpose: returns bad output, or throws like a timeout. */
public class FaultyLlmClient implements LlmClient {
    private final String badReply;
    private final boolean fail;

    private FaultyLlmClient(String badReply, boolean fail) {
        this.badReply = badReply;
        this.fail = fail;
    }

    public static FaultyLlmClient replying(String badReply) { return new FaultyLlmClient(badReply, false); }

    public static FaultyLlmClient timingOut() { return new FaultyLlmClient(null, true); }

    @Override
    public String complete(String prompt) throws Exception {
        if (fail) throw new HttpTimeoutException("simulated timeout");
        return badReply;
    }
}
