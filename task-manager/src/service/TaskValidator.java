package service;

import exception.FieldIssue;
import exception.ValidationException;
import java.util.ArrayList;
import java.util.List;
import model.Priority;
import model.Task;
import model.TaskRequest;

/** All task input rules live here. Used for user input and for model output. */
public class TaskValidator {

    /** Checks every rule, then returns a builder. Throws with ALL problems found. */
    public Task.Builder validate(TaskRequest request) {
        if (request == null) {
            throw new ValidationException("request", "must not be null");
        }
        List<FieldIssue> issues = new ArrayList<>();

        if (isBlank(request.getTitle())) {
            issues.add(new FieldIssue("title", "must not be empty"));
        }
        if (isBlank(request.getDescription())) {
            issues.add(new FieldIssue("description", "must not be empty"));
        }
        if (!"true".equals(request.getCompleted()) && !"false".equals(request.getCompleted())) {
            issues.add(new FieldIssue("completed", "must be exactly \"true\" or \"false\""));
        }
        if (request.getDueDate() != null && !isRealDate(request.getDueDate())) {
            issues.add(new FieldIssue("dueDate", "must be a real date in YYYY-MM-DD format"));
        }
        Priority priority = null;
        if (request.getPriority() != null) {
            priority = toPriority(request.getPriority());
            if (priority == null) {
                issues.add(new FieldIssue("priority", "must be LOW, MEDIUM, or HIGH"));
            }
        }

        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }
        return new Task.Builder(request.getTitle().strip(), request.getDescription().strip(),
                        "true".equals(request.getCompleted()))
                .dueDate(request.getDueDate())
                .priority(priority);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static Priority toPriority(String value) {
        for (Priority p : Priority.values()) {
            if (p.name().equals(value)) return p;
        }
        return null;
    }

    static boolean isRealDate(String date) {
        if (date.length() != 10 || date.charAt(4) != '-' || date.charAt(7) != '-') return false;
        for (int i = 0; i < date.length(); i++) {
            if (i == 4 || i == 7) continue;
            char c = date.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        int year = Integer.parseInt(date.substring(0, 4));
        int month = Integer.parseInt(date.substring(5, 7));
        int day = Integer.parseInt(date.substring(8, 10));
        if (year < 1 || month < 1 || month > 12 || day < 1) return false;

        int[] daysInMonth = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
        boolean leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
        int max = (month == 2 && leap) ? 29 : daysInMonth[month - 1];
        return day <= max;
    }
}
