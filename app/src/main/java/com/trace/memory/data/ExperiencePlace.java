package com.trace.memory.data;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.trace.data.model.Place;

@Entity(tableName = "experience_places",
        primaryKeys = {"experienceId", "placeId"},
        foreignKeys = {
                @ForeignKey(entity = Experience.class, parentColumns = "id", childColumns = "experienceId", onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = Place.class, parentColumns = "id", childColumns = "placeId", onDelete = ForeignKey.CASCADE)
        },
        indices = {@Index("placeId")})
public class ExperiencePlace {
    public long experienceId;
    public long placeId;
}
