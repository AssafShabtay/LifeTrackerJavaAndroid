package com.trace.memory.data;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;
import com.trace.data.model.Place;

/** User-authored geography, kept separate from provider metadata. */
@Entity(tableName="place_details",foreignKeys=@ForeignKey(entity=Place.class,parentColumns="id",childColumns="placeId",onDelete=ForeignKey.CASCADE))
public class PlaceDetails {
    @PrimaryKey public long placeId;
    public String label;
    public String city;
    public String country;
}
