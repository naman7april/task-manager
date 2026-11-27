package api;

import exception.ApiException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import model.Task;
import model.TaskQuery;
import model.TaskRequest;
import service.DeleteResult;
import service.PageResult;
import service.TaskService;

/** Public operations. Every method returns an ApiResponse and never throws. */
public class TaskApi {
    private final TaskService service;
    private final IdempotencyStore idempotency = IdempotencyStore.getInstance();

    public TaskApi(TaskService service) {
        this.service = service;
    }

    public ApiResponse createTask(TaskRequest request, String idempotencyKey) {
        try {
            String fingerprint = IdempotencyStore.fingerprint("createTask", requestFingerprint(request));
            return idempotency.execute(idempotencyKey, fingerprint,
                    () -> new ApiResponse(201, toMap(service.create(request))));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse createTaskFromText(String text, String idempotencyKey) {
        try {
            String fingerprint = IdempotencyStore.fingerprint("createTaskFromText", text);
            return idempotency.execute(idempotencyKey, fingerprint,
                    () -> new ApiResponse(201, toMap(service.createFromText(text))));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse getTask(int id) {
        try {
            return new ApiResponse(200, toMap(service.get(id)));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse listTasks(TaskQuery query) {
        try {
            PageResult result = service.list(query);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("items", toMaps(result.getItems()));
            body.put("page", result.getPage());
            body.put("pageSize", result.getPageSize());
            body.put("totalItems", result.getTotalItems());
            body.put("totalPages", result.getTotalPages());
            return new ApiResponse(200, body);
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse listByPriority(String level) {
        try {
            return new ApiResponse(200, itemsBody(service.listByPriority(level)));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse updateTask(int id, TaskRequest request) {
        try {
            return new ApiResponse(200, toMap(service.update(id, request)));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse deleteTask(int id) {
        try {
            DeleteResult result = service.delete(id);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("deletedId", result.getDeletedId());
            body.put("deletedSubtaskIds", result.getDeletedSubtaskIds());
            return new ApiResponse(200, body);
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse createSubtask(int parentId, TaskRequest request) {
        try {
            return new ApiResponse(201, toMap(service.createSubtask(parentId, request)));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse listSubtasks(int parentId) {
        try {
            return new ApiResponse(200, itemsBody(service.listSubtasks(parentId)));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    public ApiResponse breakDownTask(int id, String idempotencyKey) {
        try {
            String fingerprint = IdempotencyStore.fingerprint("breakDownTask", String.valueOf(id));
            return idempotency.execute(idempotencyKey, fingerprint,
                    () -> new ApiResponse(201, itemsBody(service.breakDown(id))));
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return internalError(e);
        }
    }

    // ---------- helpers ----------

    private static ApiResponse internalError(Exception e) {
        // Log the cause for the developer, but never send internal details to the caller.
        System.err.println("Unexpected error: " + e);
        return ErrorResponseFactory.from(new ApiException(500, "INTERNAL_ERROR", "Unexpected server error"));
    }

    private static String requestFingerprint(TaskRequest r) {
        if (r == null) return null;
        return IdempotencyStore.fingerprint(r.getTitle(), r.getDescription(), r.getCompleted(),
                r.getDueDate(), r.getPriority());
    }

    private static Map<String, Object> toMap(Task task) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", task.getId());
        map.put("title", task.getTitle());
        map.put("description", task.getDescription());
        map.put("completed", task.isCompleted());
        map.put("dueDate", task.getDueDate());
        map.put("priority", task.getPriority().name());
        map.put("parentId", task.getParentId());
        map.put("createdAt", task.getCreatedAt());
        return map;
    }

    private static List<Object> toMaps(List<Task> tasks) {
        List<Object> list = new ArrayList<>();
        for (Task task : tasks) list.add(toMap(task));
        return list;
    }

    private static Map<String, Object> itemsBody(List<Task> tasks) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", toMaps(tasks));
        return body;
    }
}
