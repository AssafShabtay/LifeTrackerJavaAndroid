package com.trace.data.model;

import static com.trace.tracking.location.LocationService.TAG;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.util.Log;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.trace.util.ErrorLogger;
import com.trace.util.Logger;

import java.util.Date;
import java.util.List;
import java.util.Objects;
@Entity(tableName = "still_locations", indices = @androidx.room.Index("startTimeDate"),
        foreignKeys = @ForeignKey(
                entity = Place.class,
                parentColumns = "id",
                childColumns = "placeId",
                onDelete = ForeignKey.SET_NULL
        )
)
public class StillLocation implements TimelineItem {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private Double lat;
    private Double lng;
    private Date startTimeDate;
    private Date endTimeDate;
    private String wasSupposedToBeActivity;

    @ColumnInfo(index = true)
    // correlates to the place table
    private Long placeId;

    private String placeName;
    private String category;
    private String icon;
    private Integer color;
    private boolean isStop;
    private String placeAddress;
    private String geofencePlaceId;


    public StillLocation copy() {
        StillLocation copy = new StillLocation();
        copy.id = this.id;
        copy.lat = this.lat;
        copy.lng = this.lng;
        copy.startTimeDate = (this.startTimeDate != null) ? new Date(this.startTimeDate.getTime())
                                                          : null;
        copy.endTimeDate = (this.endTimeDate != null) ? new Date(this.endTimeDate.getTime())
                                                      : null;
        copy.wasSupposedToBeActivity = this.wasSupposedToBeActivity;
        copy.placeId = this.placeId;
        copy.placeName = this.placeName;
        copy.category = this.category;
        copy.icon = this.icon;
        copy.color = this.color;
        copy.isStop = this.isStop;
        copy.placeAddress = this.placeAddress;
        copy.geofencePlaceId = this.geofencePlaceId;
        return copy;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        StillLocation that = (StillLocation) o;
        return id == that.id && isStop == that.isStop && Objects.equals(lat, that.lat) && Objects.equals(lng, that.lng) && Objects.equals(startTimeDate, that.startTimeDate) && Objects.equals(endTimeDate, that.endTimeDate) && Objects.equals(wasSupposedToBeActivity, that.wasSupposedToBeActivity) && Objects.equals(placeId, that.placeId) && Objects.equals(placeName, that.placeName) && Objects.equals(category, that.category) && Objects.equals(icon, that.icon) && Objects.equals(color, that.color) && Objects.equals(placeAddress, that.placeAddress) && Objects.equals(geofencePlaceId, that.geofencePlaceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, lat, lng, startTimeDate, endTimeDate, wasSupposedToBeActivity, placeId, placeName, category, icon, color, isStop, placeAddress, geofencePlaceId);
    }

    public String getGeofencePlaceId() {
        return geofencePlaceId;
    }

    public void setGeofencePlaceId(String geofencePlaceId) {
        this.geofencePlaceId = geofencePlaceId;
    }


    @Ignore
    private StillLocation originalStill;

    public StillLocation getOriginalStill() {
        return originalStill;
    }

    public void setOriginalStill(StillLocation originalStill) {
        this.originalStill = originalStill;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public Double getLat() {
        return lat;
    }

    public void setLat(Double lat) {
        this.lat = lat;
    }

    public Double getLng() {
        return lng;
    }

    public void setLng(Double lng) {
        this.lng = lng;
    }

    @Override
    public Date getStartTimeDate() {
        return startTimeDate;
    }

    public void setStartTimeDate(Date startTimeDate) {
        this.startTimeDate = startTimeDate;
    }

    @Override
    public Date getEndTimeDate() {
        return endTimeDate;
    }

    public void setEndTimeDate(Date endTimeDate) {
        this.endTimeDate = endTimeDate;
    }

    public String getWasSupposedToBeActivity() {
        return wasSupposedToBeActivity;
    }

    public void setWasSupposedToBeActivity(String wasSupposedToBeActivity) {
        this.wasSupposedToBeActivity = wasSupposedToBeActivity;
    }

    public Long getPlaceId() {
        return placeId;
    }

    public void setPlaceId(Long placeId) {
        this.placeId = placeId;
    }

    public String getPlaceName() {
        return placeName;
    }

    public void setPlaceName(String placeName) {
        this.placeName = placeName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public Integer getColor() {
        return color;
    }

    public void setColor(Integer color) {
        this.color = color;
    }

    public boolean getIsStop() {
        return isStop;
    }

    public void setIsStop(boolean stop) {
        isStop = stop;
    }

    public String getPlaceAddress() {
        return placeAddress;
    }
    public void setPlaceAddress(String placeAddress) {
        this.placeAddress = placeAddress;
    }
    public void setPlaceAddressAndUpdateCoordinates(String placeAddress, Context context) {
        if (context == null) return;
        Geocoder coder = new Geocoder(context);
        this.placeAddress = placeAddress;
        try {
            List<Address> addresses = coder.getFromLocationName(placeAddress, 1);
            if (addresses != null && !addresses.isEmpty()) {
                double longitude = 0;
                double latitude = 0;
                for (Address add : addresses) {//TODO ACCOUNT FOR MULTIPLE DIFFRENT ADDRESS THAT COULD BE IN DIFFRENT COUNTRIES
                    longitude = add.getLongitude();
                    latitude = add.getLatitude();
                    Log.w(TAG, "found coordinates" + latitude + " " + longitude);
                    break; //TODO REMOVE THIS BREAK
                }
                this.lng = longitude;
                this.lat = latitude;
            } else {
                String msg = String.format(TAG + "WARNING: No coordinates found for address: " + placeAddress);
                Log.w(TAG, msg);
                Logger.saveLog(context, msg);

            }
        } catch (Exception e) {
            ErrorLogger.logError(context, TAG, "Error", e);
            String msg = String.format(TAG + "ERROR: Cant find coordinates for still location ");
            Log.w(TAG, msg);
            Logger.saveLog(context, msg);
            // In case of an exception, lat and lng will also not be updated.
        }
    }
}