package com.trace.data.model;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;

import com.trace.ui.general.ColorAndIcons;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Entity(tableName = "movement_activities")
public class MovementActivity extends BaseActivity {

    @ColumnInfo(name = "activityTypeName")
    private String activityTypeName;

    private Double startLat;
    private Double startLng;
    private Double endLat;
    private Double endLng;

    @Ignore
    private List<StillLocation> stops = new ArrayList<>();

    public MovementActivity() {
    }

    public MovementActivity(String activityTypeName) {
        this.activityTypeName = activityTypeName;
    }

    public static MovementActivity createFromTypeName(String typeName) {
        if (typeName == null) {
            return new UnknownMovementActivity("Movement");
        }
        String lower = typeName.toLowerCase().trim();
        if (lower.contains("walking") || lower.contains("foot")) {
            return new WalkingActivity();
        } else if (lower.contains("running")) {
            return new RunningActivity();
        } else if (lower.contains("cycling") || lower.contains("bicycle")) {
            return new CyclingActivity();
        } else if (lower.contains("driving") || lower.contains("vehicle")) {
            return new DrivingActivity();
        } else {
            return new UnknownMovementActivity(typeName);
        }
    }

    public String getActivityTypeName() {
        return activityTypeName;
    }

    public void setActivityTypeName(String activityTypeName) {
        this.activityTypeName = activityTypeName;
    }

    @Override
    public int getColorRes() {
        int[] colorAndIcon = ColorAndIcons.getMovementColorAndIcon(getActivityTypeName() != null ? getActivityTypeName() : "");
        return colorAndIcon[0];
    }

    @Override
    public int getIconRes() {
        int[] colorAndIcon = ColorAndIcons.getMovementColorAndIcon(getActivityTypeName() != null ? getActivityTypeName() : "");
        return colorAndIcon[1];
    }

    public MovementActivity copy() {
        MovementActivity copy = createFromTypeName(this.getActivityTypeName());
        copyTo(copy);
        return copy;
    }

    protected void copyTo(MovementActivity copy) {
        copy.id = this.id;
        copy.activityTypeName = this.getActivityTypeName();
        copy.startLat = this.startLat;
        copy.startLng = this.startLng;
        copy.endLat = this.endLat;
        copy.endLng = this.endLng;
        copy.startTimeDate = (this.startTimeDate != null) ? new Date(this.startTimeDate.getTime())
                                                          : null;
        copy.endTimeDate = (this.endTimeDate != null) ? new Date(this.endTimeDate.getTime())
                                                      : null;
        if (this.stops != null) {
            List<StillLocation> copiedStops = new ArrayList<>();
            for (StillLocation stop : this.stops) {
                copiedStops.add(stop.copy());
            }
            copy.stops = copiedStops;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof MovementActivity)) return false;
        MovementActivity that = (MovementActivity) o;
        return id == that.id && Objects.equals(getActivityTypeName(), that.getActivityTypeName()) && Objects.equals(startLat, that.startLat) && Objects.equals(startLng, that.startLng) && Objects.equals(endLat, that.endLat) && Objects.equals(endLng, that.endLng) && Objects.equals(startTimeDate, that.startTimeDate) && Objects.equals(endTimeDate, that.endTimeDate) && Objects.equals(stops, that.stops);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, getActivityTypeName(), startLat, startLng, endLat, endLng, startTimeDate, endTimeDate, stops);
    }

    public Double getStartLat() {
        return startLat;
    }

    public void setStartLat(Double startLat) {
        this.startLat = startLat;
    }

    public Double getStartLng() {
        return startLng;
    }

    public void setStartLng(Double startLng) {
        this.startLng = startLng;
    }

    public Double getEndLat() {
        return endLat;
    }

    public void setEndLat(Double endLat) {
        this.endLat = endLat;
    }

    public Double getEndLng() {
        return endLng;
    }

    public void setEndLng(Double endLng) {
        this.endLng = endLng;
    }

    public List<StillLocation> getStops() {
        return stops;
    }

    public void setStops(List<StillLocation> stops) {
        this.stops = stops;
    }
}
