package api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import parser.SimpleJson;

/** STAND-IN for the instructor's ApiResponse. The body is copied and cannot be modified. */
public final class ApiResponse {
    private final int statusCode;
    private final Object body;

    public ApiResponse(int statusCode, Object body) {
        this.statusCode = statusCode;
        this.body = freeze(body);
    }

    public int getStatusCode() { return statusCode; }
    public Object getBody() { return body; }
    public String toJson() { return SimpleJson.write(body); }

    @Override
    public String toString() { return statusCode + " " + toJson(); }

    private static Object freeze(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            map.forEach((k, v) -> copy.put(k, freeze(v)));
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>();
            for (Object item : list) copy.add(freeze(item));
            return Collections.unmodifiableList(copy);
        }
        return value;
    }
}
