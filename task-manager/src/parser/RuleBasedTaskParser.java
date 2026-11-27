package parser;

import java.time.LocalDate;

/**
 * Offline parser. Understands "tomorrow", "every month" and "1st" only.
 * "1st" means the next 1st of a month, counting today.
 */
public class RuleBasedTaskParser implements TaskParser {
    @Override
    public ParsedTask parse(String text, String today) {
        LocalDate now = LocalDate.parse(today);
        String rest = " " + text.trim() + " ";
        String dueDate = null;
        String recurrence = null;

        if (containsPhrase(rest, "every month")) {
            recurrence = "monthly";
        }
        if (containsPhrase(rest, "tomorrow")) {
            dueDate = now.plusDays(1).toString();
        } else if (containsPhrase(rest, "1st")) {
            LocalDate first = now.getDayOfMonth() == 1 ? now : now.withDayOfMonth(1).plusMonths(1);
            dueDate = first.toString();
        }

        // Longest phrases first, so "on the 1st of every month" goes as one piece.
        String[] phrases = {"on the 1st of every month", "on the 1st of the month", "on the 1st",
                "every month", "tomorrow", "1st"};
        for (String phrase : phrases) {
            rest = removePhrase(rest, phrase);
        }
        String title = rest.trim();
        String prefix = "remind me to ";
        if (title.regionMatches(true, 0, prefix, 0, prefix.length())) {
            title = title.substring(prefix.length()).trim();
        }
        if (!title.isEmpty()) {
            title = title.substring(0, 1).toUpperCase() + title.substring(1);
        }
        return new ParsedTask(title, text.trim(), dueDate, recurrence);
    }

    /** Case-insensitive search for a whole phrase, so "21st" does not match "1st". */
    private static int indexOfPhrase(String text, String phrase) {
        for (int i = 0; i + phrase.length() <= text.length(); i++) {
            if (text.regionMatches(true, i, phrase, 0, phrase.length())
                    && isBoundary(text, i - 1) && isBoundary(text, i + phrase.length())) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isBoundary(String text, int index) {
        return index < 0 || index >= text.length() || !Character.isLetterOrDigit(text.charAt(index));
    }

    private static boolean containsPhrase(String text, String phrase) {
        return indexOfPhrase(text, phrase) >= 0;
    }

    private static String removePhrase(String text, String phrase) {
        int at = indexOfPhrase(text, phrase);
        if (at < 0) return text;
        return text.substring(0, at).stripTrailing() + " " + text.substring(at + phrase.length()).stripLeading();
    }
}
