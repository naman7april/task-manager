package parser;

import java.util.List;
import model.Task;
import model.TaskRequest;

public interface BreakdownStrategy {
    /** Proposes subtasks. The service validates them before saving. */
    List<TaskRequest> breakDown(Task task);
}
