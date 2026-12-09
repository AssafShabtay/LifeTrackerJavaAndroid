package com.trace.data.model;

import com.trace.ui.general.ColorAndIcons;

public class UnknownMovementActivity extends MovementActivity {
    private String customTypeName;

    public UnknownMovementActivity() {
        super("Unknown");
    }

    public UnknownMovementActivity(String customTypeName) {
        super(customTypeName);
        this.customTypeName = customTypeName;
    }

    @Override
    public String getActivityTypeName() {
        if (customTypeName != null && !customTypeName.isEmpty()) {
            return customTypeName;
        }
        String stored = super.getActivityTypeName();
        return (stored != null && !stored.isEmpty()) ? stored : "Movement";
    }

    @Override
    public void setActivityTypeName(String activityTypeName) {
        this.customTypeName = activityTypeName;
        super.setActivityTypeName(activityTypeName);
    }

    @Override
    public int getColorRes() {
        int[] colorAndIcon = ColorAndIcons.getMovementColorAndIcon(getActivityTypeName());
        return colorAndIcon[0];
    }

    @Override
    public int getIconRes() {
        int[] colorAndIcon = ColorAndIcons.getMovementColorAndIcon(getActivityTypeName());
        return colorAndIcon[1];
    }
}
