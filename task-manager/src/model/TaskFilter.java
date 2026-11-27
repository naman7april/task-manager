package model;

import exception.FieldIssue;
import java.util.List;

/** One filtering rule. */
public interface TaskFilter {
    boolean matches(Task task);

    /** Adds a problem to the list if the filter was given a bad value. */
    default void validate(List<FieldIssue> issues) { }
}
