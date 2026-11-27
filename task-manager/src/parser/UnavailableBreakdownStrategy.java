package parser;

import exception.ServiceUnavailableException;
import java.util.List;
import model.Task;
import model.TaskRequest;

public class UnavailableBreakdownStrategy implements BreakdownStrategy {
    @Override
    public List<TaskRequest> breakDown(Task task) {
        throw new ServiceUnavailableException("LLM_API_KEY is not set");
    }
}
