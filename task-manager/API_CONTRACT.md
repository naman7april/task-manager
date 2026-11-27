# API Contract

Every operation is a method on `TaskApi` and returns an `ApiResponse` (status code and JSON body). No operation throws for the cases below.

## Objects

### Task (response)

| Field | JSON type | Notes |
|---|---|---|
| `id` | number | Assigned by the repository, starting at 1 |
| `title` | string | Leading and trailing whitespace removed |
| `description` | string | Leading and trailing whitespace removed |
| `completed` | boolean | |
| `dueDate` | string or null | `YYYY-MM-DD` |
| `priority` | string | `LOW`, `MEDIUM`, `HIGH` |
| `parentId` | number or null | Set only on subtasks |
| `createdAt` | number | Milliseconds since 1970-01-01 UTC |

### TaskRequest (input, all values are strings)

| Field | Required | Rule |
|---|---|---|
| `title` | yes | Not empty or blank |
| `description` | yes | Not empty or blank |
| `completed` | yes | Exactly `"true"` or `"false"` |
| `dueDate` | no (`null`) | A real date, `YYYY-MM-DD`, year 0001 to 9999. An empty string is invalid |
| `priority` | no (`null` means `MEDIUM`) | Exactly `LOW`, `MEDIUM` or `HIGH` |

A `null` request is invalid. All field problems are reported together.

### TaskQuery (input, all optional)

| Field | Default | Rule |
|---|---|---|
| `completed` | any | `true` or `false` |
| `priority` | any | `LOW`, `MEDIUM`, `HIGH` |
| `search` | none | Case-insensitive match in title or description. Blank is ignored |
| `sortBy` | `createdAt` | `createdAt`, `dueDate`, or another registered sort |
| `order` | `asc` | `asc` or `desc` |
| `page` | 1 | 1 or greater |
| `pageSize` | 10 | 1 to 100 |

Filters are combined with AND, then results are sorted, then paged. A `null` query uses all defaults. Tasks without a `dueDate` sort last in both directions.

## Operations

### createTask(TaskRequest request, String idempotencyKey)
- **201:** the new Task.
- **400:** invalid request or blank key. **422:** key conflict.

### getTask(int id)
- **200:** the Task. **404:** unknown id.

### listTasks(TaskQuery query)
- **200:** `{"items": [Task], "page": n, "pageSize": n, "totalItems": n, "totalPages": n}`. Includes subtasks. A page past the end has empty `items`. With no matches, `totalPages` is 0.
- **400:** invalid query value.

### listByPriority(String level)
- **200:** `{"items": [Task]}`, in id order, not paged.
- **400:** `level` is not `LOW`, `MEDIUM` or `HIGH`.

### updateTask(int id, TaskRequest request)
Replaces every editable field. `id`, `parentId` and `createdAt` do not change. An omitted `dueDate` is cleared and an omitted `priority` becomes `MEDIUM`.
- **200:** the updated Task. **400:** invalid request. **404:** unknown id (checked first).

### deleteTask(int id)
Also deletes the task's subtasks.
- **200:** `{"deletedId": n, "deletedSubtaskIds": [n]}`. **404:** unknown id.

### createTaskFromText(String text, String idempotencyKey)
The parsed task is open (`completed` false) with priority `MEDIUM`. A recurrence is appended to the description.
- **201:** the new Task.
- **400:** blank text or blank key. **422:** key conflict.
- **502:** model call failed or timed out, or its output was invalid. Nothing is saved.
- **503:** no API key and offline mode not selected.

### createSubtask(int parentId, TaskRequest request)
- **201:** the new Task, with `parentId` set.
- **400:** the parent is itself a subtask, or invalid request. **404:** unknown parent.
- There is no idempotency key, so retrying this call can create a duplicate.

### listSubtasks(int parentId)
- **200:** `{"items": [Task]}`. A subtask has an empty list. **404:** unknown id.

### breakDownTask(int id, String idempotencyKey)
All or nothing. Running it again without the same key adds more subtasks.
- **201:** `{"items": [Task]}`, the new subtasks only.
- **400:** the task is a subtask, or blank key. **404:** unknown id. **422:** key conflict.
- **502:** model call failed, or the reply was empty, malformed, had any invalid item or had more than 20 items. Nothing is saved.
- **503:** no API key and offline mode not selected.

## Idempotency

Applies to `createTask`, `createTaskFromText` and `breakDownTask`. A `null` key turns it off.

- Keys are shared by all three operations.
- Same key and same request: the stored response is returned. Nothing is created and the model is not called.
- Same key with a different request or operation: 422. The comparison uses the exact raw input.
- Only successful responses are stored. After a failure, the same key can be reused.
- The key is checked before the task or text is validated.
- Stored responses last until the program stops, even if the task is later changed or deleted.

## Errors

```json
{"error": {"code": "VALIDATION_ERROR", "message": "Validation failed",
           "details": [{"field": "title", "issue": "must not be empty"}]}}
```

`code` and `message` are always strings. `details` is always an array and may be empty. Each entry has string `field` and `issue` values. For breakdown items, `field` looks like `subtasks[1].title` (counting from 0).

| Status | Code | Meaning |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Invalid input, or an action not allowed on a subtask |
| 404 | `NOT_FOUND` | Unknown task id |
| 422 | `IDEMPOTENCY_CONFLICT` | Key reused for a different request |
| 500 | `INTERNAL_ERROR` | Unexpected failure. No internal details are returned |
| 502 | `BAD_GATEWAY` | The model failed or returned unacceptable output |
| 503 | `SERVICE_UNAVAILABLE` | `LLM_API_KEY` is not set |
