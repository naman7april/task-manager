package parser;

import java.util.ArrayList;
import java.util.List;
import model.Task;
import model.TaskRequest;

/** Offline strategy: splits the description on commas and the word "and". */
public class RuleBasedBreakdownStrategy implements BreakdownStrategy {
    @Override
    public List<TaskRequest> breakDown(Task task) {
        List<TaskRequest> result = new ArrayList<>();
        StringBuilder piece = new StringBuilder();
        // Working word by word means "sand" or "Andy" are never split.
        for (String word : task.getDescription().replace(",", " , ").trim().split("\\s+")) {
            if (word.equals(",") || word.equalsIgnoreCase("and")) {
                addPiece(result, piece);
            } else {
                piece.append(word).append(' ');
            }
        }
        addPiece(result, piece);
        return result;
    }

    private static void addPiece(List<TaskRequest> result, StringBuilder piece) {
        String text = piece.toString().trim();
        piece.setLength(0);
        if (!text.isEmpty()) {
            String title = text.substring(0, 1).toUpperCase() + text.substring(1);
            result.add(new TaskRequest(title, text, "false", null, null));
        }
    }
}
