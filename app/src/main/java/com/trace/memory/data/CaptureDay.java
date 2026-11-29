package com.trace.memory.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "capture_days")
public class CaptureDay {
    @PrimaryKey
    public long bucket;
}
