package model;

/** Immutable task. Create one only through {@link Builder}. */
public final class Task {
    private final int id;
    private final String title;
    private final String description;
    private final boolean completed;
    private final String dueDate;
    private final Priority priority;
    private final Integer parentId;
    private final long createdAt;

    private Task(Builder builder) {
        this.id = builder.id;
        this.title = builder.title;
        this.description = builder.description;
        this.completed = builder.completed;
        this.dueDate = builder.dueDate;
        this.priority = builder.priority;
        this.parentId = builder.parentId;
        this.createdAt = builder.createdAt;
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public boolean isCompleted() { return completed; }
    public String getDueDate() { return dueDate; }
    public Priority getPriority() { return priority; }
    public Integer getParentId() { return parentId; }
    public long getCreatedAt() { return createdAt; }
    public boolean isSubtask() { return parentId != null; }

    /** Returns a builder pre-filled with this task's values, used to make changed copies. */
    public Builder toBuilder() {
        return new Builder(title, description, completed)
                .id(id).dueDate(dueDate).priority(priority)
                .parentId(parentId).createdAt(createdAt);
    }

    @Override
    public String toString() {
        return "Task{id=" + id + ", title='" + title + "', completed=" + completed
                + ", dueDate=" + dueDate + ", priority=" + priority + ", parentId=" + parentId + "}";
    }

    public static class Builder {
        private final String title;
        private final String description;
        private final boolean completed;
        private int id;
        private String dueDate;
        private Priority priority = Priority.MEDIUM;
        private Integer parentId;
        private long createdAt = System.currentTimeMillis();

        /** The three required fields. */
        public Builder(String title, String description, boolean completed) {
            this.title = title;
            this.description = description;
            this.completed = completed;
        }

        public Builder id(int id) { this.id = id; return this; }
        public Builder dueDate(String dueDate) { this.dueDate = dueDate; return this; }
        public Builder parentId(Integer parentId) { this.parentId = parentId; return this; }
        public Builder createdAt(long createdAt) { this.createdAt = createdAt; return this; }

        public Builder priority(Priority priority) {
            this.priority = priority == null ? Priority.MEDIUM : priority;
            return this;
        }

        public Task build() {
            if (title == null || title.isBlank() || description == null || description.isBlank()) {
                throw new IllegalStateException("title and description are required");
            }
            return new Task(this);
        }
    }
}
