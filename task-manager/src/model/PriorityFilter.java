package model;

import exception.FieldIssue;
import java.util.List;

public class PriorityFilter implements TaskFilter {
    private final String level;

    public PriorityFilter(String level) { this.level = level; }

    @Override
    public boolean matches(Task task) { return task.getPriority().name().equals(level); }

    @Override
    public void validate(List<FieldIssue> issues) {
        for (Priority p : Priority.values()) {
            if (p.name().equals(level)) return;
        }
        issues.add(new FieldIssue("priority", "must be LOW, MEDIUM, or HIGH"));
    }
}
