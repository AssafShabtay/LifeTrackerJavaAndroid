package com.trace.memory.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "memory_groups")
public class MemoryGroup {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @NonNull
    public String title = "";
    @NonNull
    public String kind = "";
    public Long startTime;
    public Long endTime;
}
