package repository;

import java.util.List;
import model.Task;

public interface TaskRepository {
    /** Saves a task. An id of 0 means new: the repository assigns the next id. Returns the stored task. */
    Task save(Task task);

    /** Returns the task, or null if there is none. */
    Task findById(int id);

    /** Returns a copy of all tasks, in id order. */
    List<Task> findAll();

    /** Returns true if a task was removed. */
    boolean delete(int id);
}
