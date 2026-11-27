package app;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.ConsoleLogListener;
import java.time.LocalDate;
import model.Task;
import model.TaskQuery;
import model.TaskRequest;
import parser.LlmClient;
import parser.ParserFactory;
import repository.InMemoryTaskRepository;
import service.TaskService;

public class Main {
    private static final InMemoryTaskRepository REPOSITORY = InMemoryTaskRepository.getInstance();

    public static void main(String[] args) {
        System.out.println("Task Manager started");

        LlmClient client = ParserFactory.clientFromEnvironment();
        System.out.println(client != null
                ? "LLM_API_KEY found: using the LLM parser and breakdown."
                : "LLM_API_KEY not set: using the rule-based parser and breakdown.");

        TaskService service = newService(client, true);
        TaskApi api = new TaskApi(service);
        ConsoleLogListener console = new ConsoleLogListener();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(console);
        service.addListener(audit);

        section("CRUD");
        show("createTask", api.createTask(
                new TaskRequest("Write report", "Quarterly sales report", "false", "2026-12-10", "HIGH"), null));
        show("getTask(1)", api.getTask(1));
        show("updateTask(1)", api.updateTask(1,
                new TaskRequest("Write report", "Quarterly sales report", "true", "2026-12-10", "HIGH")));

        section("Errors");
        show("createTask with bad input", api.createTask(
                new TaskRequest("", "Something", "false", "2026-02-30", "URGENT"), null));
        show("getTask(99)", api.getTask(99));

        section("AI-native creation");
        show("createTaskFromText", api.createTaskFromText(
                "Remind me to pay rent on the 1st of every month", null));
        show("createTaskFromText without a key and without offline mode",
                new TaskApi(newService(null, false)).createTaskFromText("Call mom tomorrow", null));

        section("Subtasks and breakdown");
        ApiResponse party = api.createTask(new TaskRequest("Plan party",
                "book a venue, send invites and order a cake", "false", null, null), null);
        show("createTask", party);
        int partyId = idOf(party);
        show("createSubtask", api.createSubtask(partyId,
                new TaskRequest("Set budget", "Agree on a spending limit", "false", null, "LOW")));
        show("breakDownTask", api.breakDownTask(partyId, "breakdown-1"));
        show("listSubtasks", api.listSubtasks(partyId));
        int subtaskId = REPOSITORY.findAll().get(REPOSITORY.findAll().size() - 1).getId();
        show("breakDownTask on a subtask", api.breakDownTask(subtaskId, null));

        section("Deleting a parent deletes its subtasks");
        printRepository("Before");
        show("deleteTask(" + partyId + ")", api.deleteTask(partyId));
        printRepository("After");

        section("Idempotency");
        TaskRequest gym = new TaskRequest("Join gym", "Sign up this week", "false", null, null);
        show("createTask, key abc", api.createTask(gym, "abc"));
        show("same call again", api.createTask(gym, "abc"));
        printRepository("Only one 'Join gym' exists");
        show("same key, different request", api.createTask(
                new TaskRequest("Join pool", "Sign up this week", "false", null, null), "abc"));

        section("Filtering, search, sorting and pagination in one call");
        for (String[] item : new String[][] {{"Draft report", "2026-12-05"},
                {"Review report", "2026-12-02"}, {"File report", "2026-12-08"}}) {
            api.createTask(new TaskRequest(item[0], "Finance", "false", item[1], "HIGH"), null);
        }
        TaskQuery query = new TaskQuery.Builder().completed(false).priority("HIGH").search("REPORT")
                .sortBy("dueDate").order("asc").page(1).pageSize(2).build();
        show("listTasks", api.listTasks(query));
        show("listByPriority(HIGH)", api.listByPriority("HIGH"));
        show("listByPriority(URGENT)", api.listByPriority("URGENT"));

        section("Observer: removing a listener");
        System.out.println("Removing the console logger. No [LOG] line should follow.");
        service.removeListener(console);
        show("createTask", api.createTask(
                new TaskRequest("Quiet task", "Created silently", "false", null, null), null));
        System.out.println("The audit listener is still attached: " + audit.getCounts());
    }

    private static TaskService newService(LlmClient client, boolean useOffline) {
        return new TaskService(REPOSITORY,
                ParserFactory.createTaskParser(client, useOffline),
                ParserFactory.createBreakdownStrategy(client, useOffline),
                () -> LocalDate.now().toString());
    }

    private static int idOf(ApiResponse response) {
        return (Integer) ((java.util.Map<?, ?>) response.getBody()).get("id");
    }

    private static void section(String title) {
        System.out.println("\n=== " + title + " ===");
    }

    private static void show(String label, ApiResponse response) {
        System.out.println(label + " -> " + response);
    }

    private static void printRepository(String label) {
        System.out.println(label + ":");
        for (Task task : REPOSITORY.findAll()) {
            System.out.println("  " + task);
        }
    }
}
