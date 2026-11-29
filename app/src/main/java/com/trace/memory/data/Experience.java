package com.trace.memory.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "experiences",
        foreignKeys = {
                @ForeignKey(entity = TravelJournal.class, parentColumns = "id", childColumns = "tripId", onDelete = ForeignKey.SET_NULL)
        },
        indices = {@Index("startTime"), @Index("endTime"), @Index("tripId")})
public class Experience {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @NonNull
    public String title = "";
    public String description;
    public long startTime;
    public long endTime;
    @NonNull
    public String category = "";
    @NonNull
    public String source = "";
    public boolean confirmed;
    public boolean customized;
    public boolean hidden;
    public String coverUri;
    public Long tripId;
    public boolean tripLocked;
    public long created;
    public long updated;
}
