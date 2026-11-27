package service;

import event.TaskEventListener;
import event.TaskEvents;
import exception.ApiException;
import exception.BadGatewayException;
import exception.FieldIssue;
import exception.NotFoundException;
import exception.ValidationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import model.Task;
import model.TaskFilter;
import model.TaskQuery;
import model.TaskRequest;
import parser.BreakdownStrategy;
import parser.ParsedTask;
import parser.TaskParser;
import repository.TaskRepository;

/** Business logic. Depends only on interfaces. Also the subject in the Observer pattern. */
public class TaskService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_SUBTASKS = 20;

    private final TaskRepository repository;
    private final TaskParser parser;
    private final BreakdownStrategy breakdownStrategy;
    private final Supplier<String> today;
    private final TaskValidator validator = new TaskValidator();
    private final List<TaskEventListener> listeners = new ArrayList<>();
    private final Map<String, SortStrategy> sorts = new LinkedHashMap<>();

    /** @param today supplies the current date as YYYY-MM-DD, so tests can fix it. */
    public TaskService(TaskRepository repository, TaskParser parser,
                       BreakdownStrategy breakdownStrategy, Supplier<String> today) {
        this.repository = repository;
        this.parser = parser;
        this.breakdownStrategy = breakdownStrategy;
        this.today = today;
        registerSort(new CreatedAtSort());
        registerSort(new DueDateSort());
    }

    public void registerSort(SortStrategy sort) { sorts.put(sort.name(), sort); }

    public void addListener(TaskEventListener listener) { listeners.add(listener); }

    public void removeListener(TaskEventListener listener) { listeners.remove(listener); }

    // ---------- CRUD ----------

    public Task create(TaskRequest request) {
        return saveNew(validator.validate(request).build());
    }

    public Task get(int id) {
        Task task = repository.findById(id);
        if (task == null) {
            throw new NotFoundException("Task " + id + " was not found");
        }
        return task;
    }

    /** Replaces all editable fields. The id, parentId and createdAt never change. */
    public Task update(int id, TaskRequest request) {
        Task old = get(id);
        Task updated = validator.validate(request)
                .id(old.getId()).parentId(old.getParentId()).createdAt(old.getCreatedAt())
                .build();
        repository.save(updated);
        notifyListeners(TaskEvents.UPDATED, updated);
        if (!old.isCompleted() && updated.isCompleted()) {
            notifyListeners(TaskEvents.COMPLETED, updated);
        }
        return updated;
    }

    public DeleteResult delete(int id) {
        Task task = get(id);
        List<Task> children = childrenOf(id);
        List<Integer> childIds = new ArrayList<>();
        for (Task child : children) {
            repository.delete(child.getId());
            childIds.add(child.getId());
        }
        repository.delete(id);
        // Notify only after everything is gone, so listeners never see a half-finished delete.
        for (Task child : children) {
            notifyListeners(TaskEvents.DELETED, child);
        }
        notifyListeners(TaskEvents.DELETED, task);
        return new DeleteResult(id, childIds);
    }

    // ---------- AI creation ----------

    public Task createFromText(String text) {
        if (text == null || text.isBlank()) {
            throw new ValidationException("text", "must not be empty");
        }
        String currentDate = today.get();
        ParsedTask parsed = callModel(() -> parser.parse(text, currentDate));
        if (parsed == null) {
            throw new BadGatewayException("The parser returned no result");
        }
        return saveNew(validateModelTask(parsed));
    }

    /** "Never trust the model": parsed output goes through the same validator as user input. */
    private Task validateModelTask(ParsedTask parsed) {
        TaskRequest request = new TaskRequest(parsed.getTitle(), parsed.getDescription(),
                "false", parsed.getDueDate(), null);
        Task task;
        try {
            task = validator.validate(request).build();
        } catch (ValidationException e) {
            throw new BadGatewayException("The model returned an invalid task", e.getDetails());
        }
        String recurrence = parsed.getRecurrence();
        if (recurrence == null) {
            return task;
        }
        if (!List.of("daily", "weekly", "monthly", "yearly").contains(recurrence)) {
            throw new BadGatewayException("The model returned an invalid task",
                    List.of(new FieldIssue("recurrence", "must be daily, weekly, monthly, or yearly")));
        }
        // Task has no recurrence field, so keep the information in the description.
        return new Task.Builder(task.getTitle(),
                        task.getDescription() + " (repeats: " + recurrence + ")", false)
                .dueDate(task.getDueDate())
                .build();
    }

    // ---------- Subtasks ----------

    public Task createSubtask(int parentId, TaskRequest request) {
        requireTopLevel(parentId);
        return saveNew(validator.validate(request).parentId(parentId).build());
    }

    public List<Task> listSubtasks(int parentId) {
        get(parentId);
        return childrenOf(parentId);
    }

    /** All or nothing: every item is validated before the first one is saved. */
    public List<Task> breakDown(int id) {
        Task parent = requireTopLevel(id);
        List<TaskRequest> requests = callModel(() -> breakdownStrategy.breakDown(parent));
        if (requests == null || requests.isEmpty()) {
            throw new BadGatewayException("The breakdown produced no subtasks");
        }
        if (requests.size() > MAX_SUBTASKS) {
            throw new BadGatewayException("The breakdown produced more than " + MAX_SUBTASKS + " subtasks");
        }
        List<Task> valid = new ArrayList<>();
        List<FieldIssue> issues = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            try {
                valid.add(validator.validate(requests.get(i)).parentId(id).build());
            } catch (ValidationException e) {
                for (FieldIssue issue : e.getDetails()) {
                    issues.add(new FieldIssue("subtasks[" + i + "]." + issue.getField(), issue.getIssue()));
                }
            }
        }
        if (!issues.isEmpty()) {
            throw new BadGatewayException("The model returned invalid subtasks", issues);
        }
        List<Task> saved = new ArrayList<>();
        for (Task task : valid) {
            saved.add(repository.save(task));
        }
        for (Task task : saved) {
            notifyListeners(TaskEvents.CREATED, task);
        }
        return saved;
    }

    // ---------- Queries ----------

    public PageResult list(TaskQuery query) {
        TaskQuery q = query == null ? new TaskQuery.Builder().build() : query;
        List<FieldIssue> issues = new ArrayList<>();
        for (TaskFilter filter : q.getFilters()) {
            filter.validate(issues);
        }
        SortStrategy sort = q.getSortBy() == null ? null : sorts.get(q.getSortBy());
        if (sort == null) {
            issues.add(new FieldIssue("sortBy", "must be one of " + String.join(", ", sorts.keySet())));
        }
        if (!"asc".equals(q.getOrder()) && !"desc".equals(q.getOrder())) {
            issues.add(new FieldIssue("order", "must be asc or desc"));
        }
        if (q.getPage() < 1) {
            issues.add(new FieldIssue("page", "must be 1 or greater"));
        }
        if (q.getPageSize() < 1 || q.getPageSize() > MAX_PAGE_SIZE) {
            issues.add(new FieldIssue("pageSize", "must be between 1 and " + MAX_PAGE_SIZE));
        }
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }

        // Order matters: filter first, then sort, then cut out one page.
        List<Task> matches = new ArrayList<>();
        for (Task task : repository.findAll()) {
            if (matchesAll(task, q.getFilters())) {
                matches.add(task);
            }
        }
        matches.sort(sort.comparator("asc".equals(q.getOrder())));

        long start = (long) (q.getPage() - 1) * q.getPageSize();
        int from = (int) Math.min(start, matches.size());
        int to = Math.min(from + q.getPageSize(), matches.size());
        return new PageResult(new ArrayList<>(matches.subList(from, to)),
                q.getPage(), q.getPageSize(), matches.size());
    }

    public List<Task> listByPriority(String level) {
        TaskFilter filter = new model.PriorityFilter(level);
        List<FieldIssue> issues = new ArrayList<>();
        filter.validate(issues);
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }
        List<Task> result = new ArrayList<>();
        for (Task task : repository.findAll()) {
            if (filter.matches(task)) result.add(task);
        }
        return result;
    }

    // ---------- helpers ----------

    private static boolean matchesAll(Task task, List<TaskFilter> filters) {
        for (TaskFilter filter : filters) {
            if (!filter.matches(task)) return false;
        }
        return true;
    }

    private Task requireTopLevel(int id) {
        Task task = get(id);
        if (task.isSubtask()) {
            throw new ValidationException("parentId",
                    "task " + id + " is a subtask and cannot have subtasks");
        }
        return task;
    }

    private List<Task> childrenOf(int parentId) {
        List<Task> children = new ArrayList<>();
        for (Task task : repository.findAll()) {
            if (task.getParentId() != null && task.getParentId() == parentId) {
                children.add(task);
            }
        }
        return children;
    }

    private Task saveNew(Task task) {
        Task saved = repository.save(task);
        notifyListeners(TaskEvents.CREATED, saved);
        return saved;
    }

    /** Turns any unexpected parser failure into a 502. ApiExceptions (502, 503) pass through. */
    private static <T> T callModel(Supplier<T> call) {
        try {
            return call.get();
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BadGatewayException("The model call failed");
        }
    }

    private void notifyListeners(String eventType, Task task) {
        // Loop over a copy so a listener may remove itself while being notified.
        for (TaskEventListener listener : new ArrayList<>(listeners)) {
            try {
                listener.onEvent(eventType, task);
            } catch (RuntimeException e) {
                // The change is already saved. A broken listener must not turn it into an error,
                // or a client could retry and create a duplicate.
                System.err.println("Listener failed on " + eventType + ": " + e.getMessage());
            }
        }
    }
}
