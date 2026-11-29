package com.trace.memory.data;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.trace.data.model.StillLocation;

@Entity(tableName = "experience_visits",
        foreignKeys = {
                @ForeignKey(entity = StillLocation.class, parentColumns = "id", childColumns = "visitId", onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = Experience.class, parentColumns = "id", childColumns = "experienceId", onDelete = ForeignKey.CASCADE)
        },
        indices = {@Index("experienceId")})
public class ExperienceVisit {
    @PrimaryKey
    public long visitId;
    public long experienceId;
}
