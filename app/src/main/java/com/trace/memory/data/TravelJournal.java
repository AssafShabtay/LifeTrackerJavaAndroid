package com.trace.memory.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "trips",
        indices = {@Index("startTime"), @Index(value = "originKey", unique = true)})
public class TravelJournal {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @NonNull
    public String title = "";
    public String destination;
    public String notes;
    public long startTime;
    public long endTime;
    public String coverUri;
    @NonNull
    public String status = "";
    public String originKey;
    public long updated;
}
