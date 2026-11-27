package app;

import api.ApiResponse;
import api.IdempotencyStore;
import api.TaskApi;
import event.AuditTrailListener;
import event.TaskEventListener;
import event.TaskEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import model.Task;
import model.TaskQuery;
import model.TaskRequest;
import parser.LlmClient;
import parser.ParsedTask;
import parser.ParserFactory;
import parser.TaskParser;
import repository.InMemoryTaskRepository;
import repository.TaskRepository;
import service.SortStrategy;
import service.TaskService;

/** Tests TaskApi with no framework, API key or internet. Exits with code 1 if anything fails. */
public class TestRunner {
    private static final String TODAY = "2026-11-27";
    private static final String GOOD_TASK =
            "{\"title\":\"Pay rent\",\"description\":\"Pay the monthly rent\",\"dueDate\":\"2026-12-01\",\"recurrence\":\"monthly\"}";
    private static final InMemoryTaskRepository REPO = InMemoryTaskRepository.getInstance();

    private static int passed;
    private static int failed;
    private static TaskService service;

    public static void main(String[] args) {
        crud();
        validation();
        aiCreation();
        subtasks();
        idempotency();
        queries();
        events();
        offlineAndKeys();
        gapsFoundOnReview();

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    // ---------- test groups ----------

    private static void crud() {
        TaskApi api = fresh(null, true);
        check("create returns 201", api.createTask(req("A"), null), 201);
        check("ids start at 1", REPO.findAll().get(0).getId() == 1);
        check("priority defaults to MEDIUM", REPO.findById(1).getPriority().name().equals("MEDIUM"));
        check("get returns 200", api.getTask(1), 200);
        check("list returns 200", api.listTasks(new TaskQuery.Builder().build()), 200);
        check("update returns 200", api.updateTask(1, req("B")), 200);
        check("update changed the title", REPO.findById(1).getTitle().equals("B"));
        check("delete returns 200", api.deleteTask(1), 200);
        check("get unknown id is 404", api.getTask(1), 404, "NOT_FOUND");
        check("update unknown id is 404", api.updateTask(99, req("x")), 404);
        check("delete unknown id is 404", api.deleteTask(99), 404);
    }

    private static void validation() {
        TaskApi api = fresh(null, true);
        ApiResponse many = api.createTask(new TaskRequest(" ", "", "yes", "2026-02-30", "URGENT"), null);
        check("invalid input is 400", many, 400, "VALIDATION_ERROR");
        check("all five problems reported at once", details(many).size() == 5);
        check("null request is 400", api.createTask(null, null), 400);
        check("completed TRUE is rejected", api.createTask(new TaskRequest("a", "b", "TRUE", null, null), null), 400);
        check("completed null is rejected", api.createTask(new TaskRequest("a", "b", null, null, null), null), 400);
        for (String bad : new String[] {"2026-02-30", "2026-02-29", "2100-02-29", "2026-13-01",
                "2026-04-31", "2026-00-10", "2026-1-05", "26-01-05", "abcd-ef-gh", "", "+026-01-01"}) {
            check("date rejected: '" + bad + "'", api.createTask(dated(bad), null), 400);
        }
        for (String good : new String[] {"2028-02-29", "2000-02-29", "2026-12-31"}) {
            check("date accepted: " + good, api.createTask(dated(good), null), 201);
        }
        check("invalid requests saved nothing", REPO.findAll().size() == 3);
        check("invalid update is 400", api.updateTask(1, new TaskRequest("", "d", "false", null, null)), 400);
        check("invalid update changed nothing", REPO.findById(1).getTitle().equals("t"));
        check("error shape is exact", api.getTask(42).toJson().equals(
                "{\"error\":{\"code\":\"NOT_FOUND\",\"message\":\"Task 42 was not found\",\"details\":[]}}"));
    }

    private static void aiCreation() {
        FakeLlmClient fake = new FakeLlmClient(GOOD_TASK);
        TaskApi api = fresh(fake, false);
        check("AI create is 201", api.createTaskFromText("pay rent on the 1st", null), 201);
        check("recurrence kept in description",
                REPO.findById(1).getDescription().endsWith("(repeats: monthly)"));
        check("prompt includes today", fake.getLastPrompt().contains(TODAY));
        check("blank text is 400", api.createTaskFromText("  ", null), 400);
        check("blank text does not call the model", fake.getCalls() == 1);

        check("fenced JSON is accepted",
                fresh(new FakeLlmClient("```json\n" + GOOD_TASK + "\n```"), false).createTaskFromText("x", null), 201);

        String[][] badReplies = {
            {"empty title", "{\"title\":\"\",\"description\":\"d\"}"},
            {"missing description", "{\"title\":\"t\"}"},
            {"blank description with recurrence", "{\"title\":\"t\",\"description\":\" \",\"recurrence\":\"monthly\"}"},
            {"impossible date", "{\"title\":\"t\",\"description\":\"d\",\"dueDate\":\"2026-02-30\"}"},
            {"wrong type", "{\"title\":5,\"description\":\"d\"}"},
            {"unknown recurrence", "{\"title\":\"t\",\"description\":\"d\",\"recurrence\":\"sometimes\"}"},
            {"not JSON", "Sure! Here is your task."},
            {"truncated JSON", "{\"title\":\"t\""},
            {"text after JSON", GOOD_TASK + " hope this helps"},
            {"JSON array", "[1,2]"},
            {"bad unicode escape", "{\"title\":\"\\uZZZZ\"}"},
            {"deeply nested", "[".repeat(100000)},
            {"empty reply", ""},
        };
        for (String[] bad : badReplies) {
            TaskApi faulty = fresh(FaultyLlmClient.replying(bad[1]), false);
            check("bad reply is 502: " + bad[0], faulty.createTaskFromText("x", null), 502, "BAD_GATEWAY");
            check("nothing saved: " + bad[0], REPO.findAll().isEmpty());
        }
        TaskApi slow = fresh(FaultyLlmClient.timingOut(), false);
        check("timeout is 502", slow.createTaskFromText("x", null), 502);
        check("nothing saved after timeout", REPO.findAll().isEmpty());
    }

    private static void subtasks() {
        TaskApi api = fresh(new FakeLlmClient("Book venue|Find a hall\nSend invites|Email guests"), false);
        api.createTask(req("Party"), null);
        check("create subtask is 201", api.createSubtask(1, req("Cake")), 201);
        check("subtask has parentId", REPO.findById(2).getParentId() == 1);
        check("update keeps parentId", api.updateTask(2, req("Pie")), 200);
        check("parentId unchanged", REPO.findById(2).getParentId() == 1);
        check("subtask of subtask is 400", api.createSubtask(2, req("x")), 400);
        check("breaking down a subtask is 400", api.breakDownTask(2, null), 400);
        check("subtask of unknown parent is 404", api.createSubtask(99, req("x")), 404);
        check("list subtasks is 200", api.listSubtasks(1), 200);
        check("list subtasks of unknown id is 404", api.listSubtasks(99), 404);
        check("break down unknown id is 404", api.breakDownTask(99, null), 404);
        check("break down is 201", api.breakDownTask(1, null), 201);
        check("two subtasks added", REPO.findAll().size() == 4);
        api.createTask(req("Other"), null);
        check("delete parent is 200", api.deleteTask(1), 200);
        check("only the unrelated task remains", REPO.findAll().size() == 1);

        String tooMany = "a|b\n".repeat(21);
        for (String bad : new String[] {"Good|fine\n|no title", "Good|fine\nNoSeparator", "a|b|c",
                "Good|fine\nTitle|", "", tooMany}) {
            TaskApi faulty = fresh(FaultyLlmClient.replying(bad), false);
            faulty.createTask(req("P"), null);
            String label = bad.length() > 30 ? "21 lines" : bad.replace("\n", "\\n");
            check("bad breakdown is 502: '" + label + "'", faulty.breakDownTask(1, null), 502);
            check("saved none: '" + label + "'", REPO.findAll().size() == 1);
        }
        TaskApi slow = fresh(FaultyLlmClient.timingOut(), false);
        slow.createTask(req("P"), null);
        check("breakdown timeout is 502", slow.breakDownTask(1, null), 502);
    }

    private static void idempotency() {
        FakeLlmClient fake = new FakeLlmClient(GOOD_TASK);
        TaskApi api = fresh(fake, false);
        ApiResponse first = api.createTask(req("A"), "k1");
        ApiResponse again = api.createTask(req("A"), "k1");
        check("repeat returns the same response", first.toJson().equals(again.toJson()));
        check("repeat creates nothing", REPO.findAll().size() == 1);
        check("same key, different request is 422", api.createTask(req("B"), "k1"), 422, "IDEMPOTENCY_CONFLICT");
        check("same key, different operation is 422", api.createTaskFromText("A", "k1"), 422);
        api.createTaskFromText("rent", "k2");
        check("AI repeat is 201", api.createTaskFromText("rent", "k2"), 201);
        check("AI repeat does not call the model", fake.getCalls() == 1);
        check("blank key is 400", api.createTask(req("C"), "  "), 400);
        api.createTask(req("N"), null);
        api.createTask(req("N"), null);
        check("null key always creates", REPO.findAll().size() == 4);
        check("failed request is 400", api.createTask(req(""), "k3"), 400);
        check("same key works after fixing input", api.createTask(req("Fixed"), "k3"), 201);
        api.createTask(new TaskRequest("a;1:b", "c", "false", null, null), "k4");
        check("separator characters cannot fake a match",
                api.createTask(new TaskRequest("a", "b;1:c", "false", null, null), "k4"), 422);

        FakeLlmClient breakdown = new FakeLlmClient("a|b\nc|d");
        TaskApi b = fresh(breakdown, false);
        b.createTask(req("P"), null);
        b.createTask(req("Q"), null);
        b.breakDownTask(1, "bk");
        check("breakdown repeat is 201", b.breakDownTask(1, "bk"), 201);
        check("breakdown repeat creates nothing", REPO.findAll().size() == 4);
        check("breakdown repeat does not call the model", breakdown.getCalls() == 1);
        check("breakdown key on another id is 422", b.breakDownTask(2, "bk"), 422);

        // A failed model call must not use up the key.
        TaskApi broken = fresh(FaultyLlmClient.timingOut(), false);
        check("model failure with key is 502", broken.createTaskFromText("rent", "retry"), 502);
        TaskApi fixed = new TaskApi(newService(new FakeLlmClient(GOOD_TASK), false));
        check("retry with the same key succeeds", fixed.createTaskFromText("rent", "retry"), 201);
    }

    private static void queries() {
        TaskApi api = fresh(null, true);
        api.createTask(new TaskRequest("Alpha report", "d", "false", "2026-12-03", "HIGH"), null);
        api.createTask(new TaskRequest("Beta", "the REPORT draft", "false", "2026-12-01", "HIGH"), null);
        api.createTask(new TaskRequest("Gamma report", "d", "false", null, "HIGH"), null);
        api.createTask(new TaskRequest("Delta report", "d", "true", "2026-11-30", "HIGH"), null);
        api.createTask(new TaskRequest("Epsilon report", "d", "false", "2026-12-02", "LOW"), null);

        TaskQuery.Builder combined = new TaskQuery.Builder().completed(false).priority("HIGH")
                .search("report").sortBy("dueDate").order("asc").pageSize(2);
        check("combined query page 1", ids(api.listTasks(combined.build())).equals(List.of(2, 1)));
        check("combined query page 2", ids(api.listTasks(combined.page(2).build())).equals(List.of(3)));
        ApiResponse beyond = api.listTasks(combined.page(9).build());
        check("page beyond the end is 200", beyond, 200);
        check("page beyond the end is empty", ids(beyond).isEmpty());
        check("huge page number does not overflow",
                api.listTasks(new TaskQuery.Builder().page(Integer.MAX_VALUE).pageSize(100).build()), 200);
        check("dueDate desc keeps undated last", ids(api.listTasks(
                new TaskQuery.Builder().sortBy("dueDate").order("desc").build())).equals(List.of(1, 5, 2, 4, 3)));
        check("createdAt desc", ids(api.listTasks(
                new TaskQuery.Builder().order("desc").build())).equals(List.of(5, 4, 3, 2, 1)));
        check("null query uses defaults", ids(api.listTasks(null)).size() == 5);
        check("custom filter plugs in", ids(api.listTasks(
                new TaskQuery.Builder().filter(task -> task.getDueDate() == null).build())).equals(List.of(3)));
        service.registerSort(new SortStrategy() {
            @Override
            public String name() { return "title"; }

            @Override
            public java.util.Comparator<Task> comparator(boolean ascending) {
                java.util.Comparator<Task> byTitle = java.util.Comparator.comparing(Task::getTitle);
                return ascending ? byTitle : byTitle.reversed();
            }
        });
        check("custom sort plugs in", ids(api.listTasks(
                new TaskQuery.Builder().sortBy("title").build())).equals(List.of(1, 2, 4, 5, 3)));
        for (int i = 0; i < 10; i++) api.createTask(req("more"), null);
        check("default page size is 10", ids(api.listTasks(null)).size() == 10);
        check("page 0 is 400", api.listTasks(new TaskQuery.Builder().page(0).build()), 400);
        check("pageSize 0 is 400", api.listTasks(new TaskQuery.Builder().pageSize(0).build()), 400);
        check("pageSize 101 is 400", api.listTasks(new TaskQuery.Builder().pageSize(101).build()), 400);
        check("bad sortBy is 400", api.listTasks(new TaskQuery.Builder().sortBy("name").build()), 400);
        check("null sortBy is 400", api.listTasks(new TaskQuery.Builder().sortBy(null).build()), 400);
        check("bad order is 400", api.listTasks(new TaskQuery.Builder().order("up").build()), 400);
        check("bad priority filter is 400", api.listTasks(new TaskQuery.Builder().priority("x").build()), 400);
        check("listByPriority is 200", api.listByPriority("LOW"), 200);
        check("listByPriority invalid is 400", api.listByPriority("URGENT"), 400);
        check("listByPriority null is 400", api.listByPriority(null), 400);
    }

    private static void events() {
        TaskApi api = fresh(null, true);
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(audit);
        api.createTask(req("A"), "ev");
        api.createTask(req("A"), "ev");
        check("replay sends no second event", audit.getCount(TaskEvents.CREATED) == 1);
        api.updateTask(1, new TaskRequest("A", "d", "true", null, null));
        api.updateTask(1, new TaskRequest("A", "d", "true", null, null));
        check("two updates counted", audit.getCount(TaskEvents.UPDATED) == 2);
        check("completed only on the change", audit.getCount(TaskEvents.COMPLETED) == 1);
        api.createSubtask(1, req("child"));
        api.deleteTask(1);
        check("delete counts parent and child", audit.getCount(TaskEvents.DELETED) == 2);
        service.removeListener(audit);
        api.createTask(req("B"), null);
        check("removed listener hears nothing", audit.getCount(TaskEvents.CREATED) == 2);

        TaskEventListener broken = (type, task) -> { throw new IllegalStateException("boom (expected)"); };
        service.addListener(broken);
        check("broken listener does not fail the request", api.createTask(req("C"), null), 201);
    }

    private static void offlineAndKeys() {
        TaskApi noKey = fresh(null, false);
        check("no key: AI create is 503", noKey.createTaskFromText("x", null), 503, "SERVICE_UNAVAILABLE");
        noKey.createTask(req("P"), null);
        check("no key: breakdown is 503", noKey.breakDownTask(1, null), 503);
        check("no key: nothing extra saved", REPO.findAll().size() == 1);

        TaskApi offline = fresh(null, true);
        check("rule-based create is 201",
                offline.createTaskFromText("Remind me to pay rent on the 1st of every month", null), 201);
        Task rent = REPO.findById(1);
        check("rule-based title", rent.getTitle().equals("Pay rent"));
        check("rule-based next 1st", "2026-12-01".equals(rent.getDueDate()));
        offline.createTaskFromText("Call mom tomorrow", null);
        check("rule-based tomorrow", "2026-11-28".equals(REPO.findById(2).getDueDate()));
        offline.createTaskFromText("Prepare for the 21st birthday", null);
        check("'21st' is not read as '1st'", REPO.findById(3).getDueDate() == null);
        check("rule-based with nothing left for a title is 502", offline.createTaskFromText("tomorrow", null), 502);
        offline.createTask(new TaskRequest("Trip", "buy sand, pack bags and call Andy", "false", null, null), null);
        offline.breakDownTask(4, null);
        check("rule-based breakdown makes three", REPO.findAll().size() == 7);

        TaskParser crashing = (text, today) -> { throw new NullPointerException(); };
        check("crashing custom parser is 502", withParser(crashing).createTaskFromText("x", null), 502);
        TaskParser nothing = (text, today) -> (ParsedTask) null;
        check("parser returning null is 502", withParser(nothing).createTaskFromText("x", null), 502);
    }

    private static void gapsFoundOnReview() {
        // Control characters are removed by String.trim() but do not count as blank for isBlank().
        TaskApi api = fresh(null, true);
        check("control-character title never causes a 500",
                api.createTask(req("\u0001"), null).getStatusCode() != 500);
        TaskApi model = fresh(new FakeLlmClient("{\"title\":\"\\u0001\",\"description\":\"d\"}"), false);
        check("control-character model title never causes a 500",
                model.createTaskFromText("x", null).getStatusCode() != 500);

        // The 500 path.
        TaskRepository crashing = new TaskRepository() {
            @Override
            public Task save(Task task) { throw new IllegalStateException("secret detail (expected)"); }

            @Override
            public Task findById(int id) { throw new IllegalStateException("secret detail (expected)"); }

            @Override
            public List<Task> findAll() { return List.of(); }

            @Override
            public boolean delete(int id) { return false; }
        };
        ApiResponse crash = new TaskApi(new TaskService(crashing, ParserFactory.createTaskParser(null, true),
                ParserFactory.createBreakdownStrategy(null, true), () -> TODAY)).getTask(1);
        check("unexpected failure is 500", crash, 500, "INTERNAL_ERROR");
        check("500 does not leak internals", !crash.toJson().contains("secret"));

        // Escaping and immutability.
        api = fresh(null, true);
        String awkward = "He said \"hi\" \\ then\nleft\t.";
        ApiResponse created = api.createTask(req(awkward), "frozen");
        Map<?, ?> reread = (Map<?, ?>) parser.SimpleJson.parse(created.toJson());
        check("JSON escaping round-trips", awkward.equals(reread.get("title")));
        boolean blocked = false;
        try {
            ((Map<?, ?>) created.getBody()).clear();
        } catch (UnsupportedOperationException e) {
            blocked = true;
        }
        check("a stored response cannot be modified", blocked);

        // Same key from many threads at once.
        api = fresh(null, true);
        TaskApi shared = api;
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            threads.add(new Thread(() -> shared.createTask(req("once"), "race")));
        }
        threads.forEach(Thread::start);
        for (Thread thread : threads) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        check("20 threads with one key create one task", REPO.findAll().size() == 1);
    }

    // ---------- helpers ----------

    private static TaskService newService(LlmClient client, boolean offline) {
        return new TaskService(REPO, ParserFactory.createTaskParser(client, offline),
                ParserFactory.createBreakdownStrategy(client, offline), () -> TODAY);
    }

    /** A new API over empty singletons, so tests do not affect each other. */
    private static TaskApi fresh(LlmClient client, boolean offline) {
        REPO.clear();
        IdempotencyStore.getInstance().clear();
        service = newService(client, offline);
        return new TaskApi(service);
    }

    private static TaskApi withParser(TaskParser parser) {
        return new TaskApi(new TaskService(REPO, parser,
                ParserFactory.createBreakdownStrategy(null, true), () -> TODAY));
    }

    private static TaskRequest req(String title) {
        return new TaskRequest(title, "d", "false", null, null);
    }

    private static TaskRequest dated(String date) {
        return new TaskRequest("t", "d", "false", date, null);
    }

    private static List<?> details(ApiResponse response) {
        Map<?, ?> error = (Map<?, ?>) ((Map<?, ?>) response.getBody()).get("error");
        return (List<?>) error.get("details");
    }

    private static List<Integer> ids(ApiResponse response) {
        List<Integer> ids = new ArrayList<>();
        for (Object item : (List<?>) ((Map<?, ?>) response.getBody()).get("items")) {
            ids.add((Integer) ((Map<?, ?>) item).get("id"));
        }
        return ids;
    }

    private static void check(String name, boolean ok) {
        if (ok) passed++;
        else failed++;
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
    }

    private static void check(String name, ApiResponse response, int status) {
        boolean ok = response.getStatusCode() == status;
        check(ok ? name : name + " -> got " + response, ok);
    }

    private static void check(String name, ApiResponse response, int status, String code) {
        boolean ok = response.getStatusCode() == status
                && response.toJson().contains("\"code\":\"" + code + "\"");
        check(ok ? name : name + " -> got " + response, ok);
    }
}
