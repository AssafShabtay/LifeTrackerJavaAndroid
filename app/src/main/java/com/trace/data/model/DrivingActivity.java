package com.trace.data.model;

import com.trace.R;

public class DrivingActivity extends MovementActivity {
    public DrivingActivity() {
        super("Driving");
    }

    @Override
    public String getActivityTypeName() {
        return "Driving";
    }

    @Override
    public int getColorRes() {
        return R.color.activity_vehicle;
    }

    @Override
    public int getIconRes() {
        return R.drawable.ic_car;
    }
}
