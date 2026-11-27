package repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import model.Task;

/** Singleton. Methods are synchronized so ids stay unique if threads are ever used. */
public class InMemoryTaskRepository implements TaskRepository {
    private static final InMemoryTaskRepository INSTANCE = new InMemoryTaskRepository();

    private final Map<Integer, Task> tasks = new TreeMap<>();
    private int nextId = 1;

    private InMemoryTaskRepository() { }

    public static InMemoryTaskRepository getInstance() { return INSTANCE; }

    @Override
    public synchronized Task save(Task task) {
        Task stored = task.getId() == 0 ? task.toBuilder().id(nextId++).build() : task;
        tasks.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public synchronized Task findById(int id) { return tasks.get(id); }

    @Override
    public synchronized List<Task> findAll() { return new ArrayList<>(tasks.values()); }

    @Override
    public synchronized boolean delete(int id) { return tasks.remove(id) != null; }

    /** For demos and tests only: empties the store and restarts ids at 1. */
    public synchronized void clear() {
        tasks.clear();
        nextId = 1;
    }
}
