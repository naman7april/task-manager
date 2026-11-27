package service;

import java.util.List;

public class DeleteResult {
    private final int deletedId;
    private final List<Integer> deletedSubtaskIds;

    public DeleteResult(int deletedId, List<Integer> deletedSubtaskIds) {
        this.deletedId = deletedId;
        this.deletedSubtaskIds = deletedSubtaskIds;
    }

    public int getDeletedId() { return deletedId; }
    public List<Integer> getDeletedSubtaskIds() { return deletedSubtaskIds; }
}
