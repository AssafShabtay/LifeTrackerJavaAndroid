package com.trace.memory.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Records a completed local recovery in the same transaction as the recovered records. */
@Entity(tableName="import_references")
public class ImportReference {
    @PrimaryKey @NonNull public String snapshotId="";
    public long restoredAt;
}
