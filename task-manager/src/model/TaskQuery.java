package model;

import java.util.ArrayList;
import java.util.List;

/** Optional filtering, sorting and paging settings. A null value means "not set". */
public final class TaskQuery {
    private final Boolean completed;
    private final String priority;
    private final String search;
    private final List<TaskFilter> extraFilters;
    private final String sortBy;
    private final String order;
    private final int page;
    private final int pageSize;

    private TaskQuery(Builder b) {
        this.completed = b.completed;
        this.priority = b.priority;
        this.search = b.search;
        this.extraFilters = new ArrayList<>(b.extraFilters);
        this.sortBy = b.sortBy;
        this.order = b.order;
        this.page = b.page;
        this.pageSize = b.pageSize;
    }

    /** All filters that are switched on. A task must match every one. */
    public List<TaskFilter> getFilters() {
        List<TaskFilter> filters = new ArrayList<>();
        if (completed != null) filters.add(new CompletedFilter(completed));
        if (priority != null) filters.add(new PriorityFilter(priority));
        if (search != null && !search.isBlank()) filters.add(new SearchFilter(search));
        filters.addAll(extraFilters);
        return filters;
    }

    public String getSortBy() { return sortBy; }
    public String getOrder() { return order; }
    public int getPage() { return page; }
    public int getPageSize() { return pageSize; }

    public static class Builder {
        private Boolean completed;
        private String priority;
        private String search;
        private final List<TaskFilter> extraFilters = new ArrayList<>();
        private String sortBy = "createdAt";
        private String order = "asc";
        private int page = 1;
        private int pageSize = 10;

        public Builder completed(boolean completed) { this.completed = completed; return this; }
        public Builder priority(String priority) { this.priority = priority; return this; }
        public Builder search(String search) { this.search = search; return this; }
        /** Plug in any new filter without changing this class. */
        public Builder filter(TaskFilter filter) { this.extraFilters.add(filter); return this; }
        public Builder sortBy(String sortBy) { this.sortBy = sortBy; return this; }
        public Builder order(String order) { this.order = order; return this; }
        public Builder page(int page) { this.page = page; return this; }
        public Builder pageSize(int pageSize) { this.pageSize = pageSize; return this; }
        public TaskQuery build() { return new TaskQuery(this); }
    }
}
