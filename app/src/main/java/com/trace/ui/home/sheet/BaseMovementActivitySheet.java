package com.trace.ui.home.sheet;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.ImageView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.trace.TraceApp;
import com.trace.R;
import com.trace.ui.general.ColorAndIcons;
import com.trace.util.UiFormatters;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

public abstract class BaseMovementActivitySheet extends BottomSheetDialogFragment {

    protected Button btnStartDate, btnEndDate, btnStartTime, btnEndTime;
    protected View viewSelectedColor;
    protected ImageView ivSelectedIcon;
    protected Date editedStartTime, editedEndTime;
    protected Integer selectedColor;
    protected Integer selectedIcon;

    protected String selectedActivityName;
    protected TraceApp app;
    protected AutoCompleteTextView actvActivityType;
    protected View btnSave;

    @LayoutRes
    protected abstract int getLayoutResId();

    protected abstract void onInitializeData();

    protected abstract void onSaveClicked();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(getLayoutResId(), container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        btnStartDate = view.findViewById(R.id.btnStartDate);
        btnEndDate = view.findViewById(R.id.btnEndDate);
        btnStartTime = view.findViewById(R.id.btnStartTime);
        btnEndTime = view.findViewById(R.id.btnEndTime);
        viewSelectedColor = view.findViewById(R.id.viewSelectedColor);
        ivSelectedIcon = view.findViewById(R.id.ivSelectedIcon);
        actvActivityType = view.findViewById(R.id.actvActivityType);

        btnSave = view.findViewById(R.id.btnSave);
        app = (TraceApp) requireActivity().getApplication();

        onInitializeData();

        // Setup activity type dropdown
        List<String> activityTypes = Arrays.asList("Cycling", "Walking", "Running", "Driving");
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(requireContext(), R.layout.item_dropdown_compact, activityTypes);
        actvActivityType.setAdapter(adapter);

        if (selectedActivityName != null) {
            actvActivityType.setText(selectedActivityName, false);
        }

        actvActivityType.setOnItemClickListener((parent, view1, position, id) -> {
            selectedActivityName = (String) parent.getItemAtPosition(position);
            updateIconAndColorUi();
        });

        updateIconAndColorUi();

        if (btnStartDate != null) {
            btnStartDate.setOnClickListener(v -> showDatePickerDialog(true));
        }
        if (btnEndDate != null) {
            btnEndDate.setOnClickListener(v -> showDatePickerDialog(false));
        }

        btnStartTime.setOnClickListener(v -> showTimePickerDialog(true));
        btnEndTime.setOnClickListener(v -> showTimePickerDialog(false));

        updateTimeButtons();

        if (btnSave != null) {
            btnSave.setOnClickListener(v -> onSaveClicked());
        }
    }

    // Adjust window soft input mode so software keyboard resizes the bottom sheet properly
    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    protected void updateIconAndColorUi() {
        if (selectedActivityName == null) return;
        int[] iconRes = ColorAndIcons.getMovementColorAndIcon(selectedActivityName.toLowerCase());

        selectedColor = ContextCompat.getColor(requireContext(), iconRes[0]);
        selectedIcon = iconRes[1];

        // Update color preview
        if (viewSelectedColor != null) {
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(selectedColor & 0x20FFFFFF);
            viewSelectedColor.setBackground(gd);
        }

        // Update icon preview
        if (ivSelectedIcon != null) {
            ivSelectedIcon.setImageResource(selectedIcon);
            ivSelectedIcon.setColorFilter(selectedColor);
        }
    }

    protected void updateTimeButtons() {
        if (btnStartDate != null) {
            btnStartDate.setText(editedStartTime != null ? UiFormatters.dateOnly(editedStartTime) : "Select Date");
        }
        btnStartTime.setText("Start: " + UiFormatters.timeOnly(editedStartTime));

        boolean isOngoing = (editedEndTime == null);
        if (btnEndDate != null) {
            btnEndDate.setText(isOngoing ? "Ongoing" : UiFormatters.dateOnly(editedEndTime));
            btnEndDate.setEnabled(!isOngoing);
            btnEndDate.setAlpha(isOngoing ? 0.5f : 1.0f);
        }
        btnEndTime.setText("End: " + UiFormatters.timeOnly(editedEndTime));
        btnEndTime.setEnabled(!isOngoing);
        if (isOngoing) {
            btnEndTime.setAlpha(0.5f);
        } else {
            btnEndTime.setAlpha(1.0f);
        }
    }

    protected void showDatePickerDialog(boolean isStart) {
        if (!isStart && editedEndTime == null) return;

        Date baseDate = isStart ? editedStartTime : editedEndTime;
        if (baseDate == null) baseDate = new Date();

        Calendar cal = Calendar.getInstance();
        cal.setTime(baseDate);

        DatePickerDialog picker = new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            if (isStart) {
                long durationMs = (editedEndTime != null && editedStartTime != null)
                        ? (editedEndTime.getTime() - editedStartTime.getTime())
                        : -1;

                Calendar startCal = Calendar.getInstance();
                if (editedStartTime != null) {
                    startCal.setTime(editedStartTime);
                }
                startCal.set(Calendar.YEAR, year);
                startCal.set(Calendar.MONTH, month);
                startCal.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                editedStartTime = startCal.getTime();

                if (editedEndTime != null && durationMs > 0) {
                    editedEndTime = new Date(editedStartTime.getTime() + durationMs);
                }
            } else {
                Calendar endCal = Calendar.getInstance();
                if (editedEndTime != null) {
                    endCal.setTime(editedEndTime);
                } else if (editedStartTime != null) {
                    endCal.setTime(editedStartTime);
                }
                endCal.set(Calendar.YEAR, year);
                endCal.set(Calendar.MONTH, month);
                endCal.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                editedEndTime = endCal.getTime();
            }

            updateTimeButtons();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
        picker.show();
    }

    protected void showTimePickerDialog(boolean isStart) {
        if (!isStart && editedEndTime == null) return;

        Date baseDate = (isStart) ? editedStartTime
                                  : editedEndTime;
        if (baseDate == null) baseDate = new Date();

        Calendar cal = Calendar.getInstance();
        cal.setTime(baseDate);

        TimePickerDialog picker = new TimePickerDialog(requireContext(), (view, hourOfDay, minute) -> {
            Calendar newCal = Calendar.getInstance();
            Date currentVal = (isStart) ? editedStartTime
                                        : editedEndTime;
            newCal.setTime((currentVal != null) ? currentVal
                                                : new Date());
            newCal.set(Calendar.HOUR_OF_DAY, hourOfDay);
            newCal.set(Calendar.MINUTE, minute);

            if (isStart) editedStartTime = newCal.getTime();
            else editedEndTime = newCal.getTime();

            updateTimeButtons();
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false);
        picker.show();
    }
}
