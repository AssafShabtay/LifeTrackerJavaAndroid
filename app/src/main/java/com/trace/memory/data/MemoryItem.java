package com.trace.memory.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "memory_items",
        foreignKeys = {
                @ForeignKey(entity = Experience.class, parentColumns = "id", childColumns = "experienceId", onDelete = ForeignKey.CASCADE)
        },
        indices = {@Index("experienceId"), @Index(value = "uri", unique = true), @Index("capturedAt")})
public class MemoryItem {
    @PrimaryKey(autoGenerate = true)
    public long id;
    public long experienceId;
    @NonNull
    public String kind = "";
    public String uri;
    public String body;
    public long capturedAt;
    public boolean automatic;
}
