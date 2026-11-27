package service;

import java.util.Comparator;
import model.Task;

/** One way of ordering tasks. Register new ones with TaskService.registerSort. */
public interface SortStrategy {
    /** The value used in TaskQuery.sortBy. */
    String name();

    Comparator<Task> comparator(boolean ascending);
}
