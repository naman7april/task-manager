package exception;

import java.util.List;

/** The model call failed, or the model returned something we cannot accept. */
public class BadGatewayException extends ApiException {
    public BadGatewayException(String message) {
        this(message, List.of());
    }

    public BadGatewayException(String message, List<FieldIssue> details) {
        super(502, "BAD_GATEWAY", message, details);
    }
}
