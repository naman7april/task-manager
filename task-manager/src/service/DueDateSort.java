package service;

import java.util.Comparator;
import model.Task;

/** Tasks without a due date come last in both directions. */
public class DueDateSort implements SortStrategy {
    @Override
    public String name() { return "dueDate"; }

    @Override
    public Comparator<Task> comparator(boolean ascending) {
        // YYYY-MM-DD strings sort correctly as plain text.
        Comparator<String> dates = ascending ? Comparator.naturalOrder() : Comparator.reverseOrder();
        return Comparator.comparing(Task::getDueDate, Comparator.nullsLast(dates))
                .thenComparingInt(Task::getId);
    }
}
