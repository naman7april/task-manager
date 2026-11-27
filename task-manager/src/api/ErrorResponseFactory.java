package api;

import exception.ApiException;
import exception.FieldIssue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The only place that builds the error shape. */
public final class ErrorResponseFactory {
    private ErrorResponseFactory() { }

    public static ApiResponse from(ApiException e) {
        List<Object> details = new ArrayList<>();
        for (FieldIssue issue : e.getDetails()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("field", issue.getField());
            item.put("issue", issue.getIssue());
            details.add(item);
        }
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", e.getErrorCode());
        error.put("message", e.getMessage());
        error.put("details", details);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        return new ApiResponse(e.getStatusCode(), body);
    }
}
