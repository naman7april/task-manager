package exception;

import java.util.List;

/** Base class for every expected error. */
public class ApiException extends RuntimeException {
    private final int statusCode;
    private final String errorCode;
    private final List<FieldIssue> details;

    public ApiException(int statusCode, String errorCode, String message) {
        this(statusCode, errorCode, message, List.of());
    }

    public ApiException(int statusCode, String errorCode, String message, List<FieldIssue> details) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = List.copyOf(details);
    }

    public int getStatusCode() { return statusCode; }
    public String getErrorCode() { return errorCode; }
    public List<FieldIssue> getDetails() { return details; }
}
