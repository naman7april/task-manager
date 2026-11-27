package api;

import exception.ConflictException;
import exception.ValidationException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Singleton that remembers successful responses by idempotency key. */
public final class IdempotencyStore {
    private static final IdempotencyStore INSTANCE = new IdempotencyStore();

    private final Map<String, StoredRecord> records = new HashMap<>();

    private IdempotencyStore() { }

    public static IdempotencyStore getInstance() { return INSTANCE; }

    /**
     * Runs the action at most once per key. synchronized makes "look up, run, store" one step,
     * so two threads with the same key cannot both create. The trade-off is that keyed requests
     * run one at a time, including slow model calls.
     * If the action throws, nothing is stored, so the client may retry with the same key.
     */
    public synchronized ApiResponse execute(String key, String fingerprint, Supplier<ApiResponse> action) {
        if (key == null) {
            return action.get();
        }
        if (key.isBlank()) {
            throw new ValidationException("idempotencyKey", "must not be blank when given");
        }
        StoredRecord existing = records.get(key);
        if (existing != null) {
            if (!existing.fingerprint.equals(fingerprint)) {
                throw new ConflictException("This idempotency key was already used for a different request");
            }
            return existing.response;
        }
        ApiResponse response = action.get();
        if (response.getStatusCode() >= 200 && response.getStatusCode() < 300) {
            records.put(key, new StoredRecord(fingerprint, response));
        }
        return response;
    }

    /**
     * Joins values with a length in front of each one. A plain separator is unsafe:
     * ("a|b", "c") and ("a", "b|c") would give the same string.
     */
    public static String fingerprint(String... values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (value == null) out.append("-;");
            else out.append(value.length()).append(':').append(value).append(';');
        }
        return out.toString();
    }

    /** For demos and tests only. */
    public synchronized void clear() { records.clear(); }

    private static final class StoredRecord {
        private final String fingerprint;
        private final ApiResponse response;

        private StoredRecord(String fingerprint, ApiResponse response) {
            this.fingerprint = fingerprint;
            this.response = response;
        }
    }
}
