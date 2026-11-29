package com.trace.memory.data;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.trace.data.model.MovementActivity;

@Entity(tableName = "experience_movements",
        foreignKeys = {
                @ForeignKey(entity = MovementActivity.class, parentColumns = "id", childColumns = "movementId", onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = Experience.class, parentColumns = "id", childColumns = "experienceId", onDelete = ForeignKey.CASCADE)
        },
        indices = {@Index("experienceId")})
public class ExperienceMovement {
    @PrimaryKey
    public long movementId;
    public long experienceId;
}
