package com.trace.memory.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "media_exclusions")
public class MediaExclusion {
    @PrimaryKey
    @NonNull
    public String uri = "";
}
