package event;

import java.util.LinkedHashMap;
import java.util.Map;
import model.Task;

/** Counts how many times each event type happened. */
public class AuditTrailListener implements TaskEventListener {
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    @Override
    public void onEvent(String eventType, Task task) {
        counts.put(eventType, getCount(eventType) + 1);
    }

    public int getCount(String eventType) { return counts.getOrDefault(eventType, 0); }

    public Map<String, Integer> getCounts() { return new LinkedHashMap<>(counts); }
}
