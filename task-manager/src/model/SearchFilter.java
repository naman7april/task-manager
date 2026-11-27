package model;

import java.util.Locale;

/** Case-insensitive match on title or description. */
public class SearchFilter implements TaskFilter {
    private final String needle;

    public SearchFilter(String text) { this.needle = text.toLowerCase(Locale.ROOT); }

    @Override
    public boolean matches(Task task) {
        return task.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                || task.getDescription().toLowerCase(Locale.ROOT).contains(needle);
    }
}
