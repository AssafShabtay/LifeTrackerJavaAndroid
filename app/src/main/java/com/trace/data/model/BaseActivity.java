package com.trace.data.model;

import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.room.PrimaryKey;

import java.util.Date;

public abstract class BaseActivity implements TimelineItem {
    @PrimaryKey(autoGenerate = true)
    protected long id;

    protected Date startTimeDate;
    protected Date endTimeDate;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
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

    public abstract int getColorRes();

    public abstract int getIconRes();

    public int getColor(Context context) {
        return ContextCompat.getColor(context, getColorRes());
    }
}
