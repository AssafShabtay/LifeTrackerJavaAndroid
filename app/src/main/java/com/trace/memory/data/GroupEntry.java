package com.trace.memory.data;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

@Entity(tableName = "group_entries",
        primaryKeys = {"groupId", "experienceId"},
        foreignKeys = {
                @ForeignKey(entity = MemoryGroup.class, parentColumns = "id", childColumns = "groupId", onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = Experience.class, parentColumns = "id", childColumns = "experienceId", onDelete = ForeignKey.CASCADE)
        },
        indices = {@Index("experienceId")})
public class GroupEntry {
    public long groupId;
    public long experienceId;
}
