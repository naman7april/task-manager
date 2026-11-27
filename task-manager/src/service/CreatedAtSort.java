package service;

import java.util.Comparator;
import model.Task;

public class CreatedAtSort implements SortStrategy {
    @Override
    public String name() { return "createdAt"; }

    @Override
    public Comparator<Task> comparator(boolean ascending) {
        // Tasks made in the same millisecond are ordered by id.
        Comparator<Task> byAge = Comparator.comparingLong(Task::getCreatedAt).thenComparingInt(Task::getId);
        return ascending ? byAge : byAge.reversed();
    }
}
