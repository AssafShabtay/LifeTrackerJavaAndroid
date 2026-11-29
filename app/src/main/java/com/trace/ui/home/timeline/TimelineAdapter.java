package com.trace.ui.home.timeline;

import static com.trace.ui.general.ColorAndIcons.getMovementColorAndIcon;
import static com.trace.ui.general.ColorAndIcons.getStillColor;
import static com.trace.ui.general.ColorAndIcons.getStillIconRes;
import static com.trace.util.UiFormatters.category;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.trace.R;
import com.trace.data.model.MovementActivity;
import com.trace.data.model.SleepSession;
import com.trace.data.model.StillLocation;
import com.trace.data.model.TimelineItem;
import com.trace.util.UiFormatters;

public class TimelineAdapter extends ListAdapter<TimelineItem, RecyclerView.ViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(TimelineItem item);
    }

    public interface OnEditButtonClickListener {
        void onStillEditButtonClick(StillLocation still);
        void onMovementEditButtonClick(MovementActivity movement);
        void onSleepEditButtonClick(SleepSession sleep);
    }

    public TimelineAdapter(OnItemClickListener clickListener, OnEditButtonClickListener editButtonClickListener) {
        super(new TimelineDiffCallback());
        this.clickListener = clickListener;
        this.editButtonClickListener = editButtonClickListener;
    }

    private static final int TYPE_STILL = 0;
    private static final int TYPE_MOVEMENT = 1;
    private static final int TYPE_SLEEP = 2;

    private final OnItemClickListener clickListener;
    private final OnEditButtonClickListener editButtonClickListener;
    private final TimelineUsageBadgeHelper usageBadgeHelper = new TimelineUsageBadgeHelper();

    static class TimelineDiffCallback extends DiffUtil.ItemCallback<TimelineItem> {
        @Override
        public boolean areItemsTheSame(@NonNull TimelineItem oldItem, @NonNull TimelineItem newItem) {
            if (oldItem instanceof StillLocation && newItem instanceof StillLocation) {
                return oldItem.getId() == newItem.getId();
            } else if (oldItem instanceof MovementActivity && newItem instanceof MovementActivity) {
                return oldItem.getId() == newItem.getId();
            } else if (oldItem instanceof SleepSession && newItem instanceof SleepSession) {
                return oldItem.getId() == newItem.getId();
            }
            return false;
        }

        @Override
        public boolean areContentsTheSame(@NonNull TimelineItem oldItem, @NonNull TimelineItem newItem) {
            return oldItem.equals(newItem);
        }
    }

    @Override
    public int getItemViewType(int position) {
        if (getItem(position) instanceof StillLocation) return TYPE_STILL;
        else if (getItem(position) instanceof MovementActivity) return TYPE_MOVEMENT;
        else return TYPE_SLEEP;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == TYPE_STILL) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_still_location, parent, false);
            return new StillViewHolder(view);
        } else if (viewType == TYPE_MOVEMENT) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_movement_activity, parent, false);
            return new MovementViewHolder(view);
        } else if (viewType == TYPE_SLEEP){
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_still_location, parent, false);
            return new SleepViewHolder(view);
        }
        throw new IllegalArgumentException("Unknown view type: " + viewType);
    }

    @SuppressLint("SetTextI18n")
    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        TimelineItem item = getItem(position);

        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) clickListener.onItemClick(item);
        });

        if (holder instanceof StillViewHolder) {
            // --------------- Handle still items ---------------
            StillLocation still = (StillLocation) item;
            StillViewHolder stillHolder = (StillViewHolder) holder;

            // Name
            String title = "Stationary";
            if (still.getPlaceName() != null) title = still.getPlaceName();
            stillHolder.itemTitle.setText(title);

            // Address
            if (still.getPlaceAddress() != null && !still.getPlaceAddress().isEmpty()) {
                stillHolder.itemAddress.setText(still.getPlaceAddress());
                stillHolder.itemAddress.setVisibility(View.VISIBLE);
            } else {
                stillHolder.itemAddress.setVisibility(View.GONE);
            }

            // Category
            if (still.getCategory() != null && !still.getCategory().isEmpty()) {
                stillHolder.itemCategory.setText(category(still.getCategory()));
                stillHolder.itemCategory.setVisibility(View.VISIBLE);
            } else {
                stillHolder.itemCategory.setVisibility(View.GONE);
            }

            // Time range and duration
            stillHolder.itemTimeRange.setText(UiFormatters.timeOnly(still.getStartTimeDate()) + " — " +
                    UiFormatters.timeOnly(still.getEndTimeDate()));

            stillHolder.itemDuration.setText(UiFormatters.duration(still.getStartTimeDate(), still.getEndTimeDate()));

            // Icon
            int iconXml = R.drawable.ic_still;
            if (still.getIcon() != null) {
                iconXml = getStillIconRes(still);
            }
            stillHolder.itemIcon.setImageResource(iconXml);

            // Colors
            int stillColor = getStillColor(still, stillHolder.itemView.getContext());
            stillHolder.itemTitle.setTextColor(ContextCompat.getColor(stillHolder.itemView.getContext(), R.color.journal_ink));
            stillHolder.itemIcon.setColorFilter(stillColor);
            stillHolder.iconContainer.setCardBackgroundColor((stillColor & 0x20FFFFFF) | 0x15000000);

            // The dot on the left line
            if (stillHolder.lineDot.getBackground() != null) {
                DrawableCompat.setTint(stillHolder.lineDot.getBackground().mutate(), stillColor);
            }

            // Click listener
            stillHolder.editBtn.setOnClickListener(v -> {
                if (editButtonClickListener != null) editButtonClickListener.onStillEditButtonClick(still);
            });

            // Usage badge and breakdown
            String itemKey = "still_" + still.getId();
            usageBadgeHelper.bindUsageBadgeAndBreakdown(
                    stillHolder.itemView.getContext(),
                    itemKey,
                    still.getStartTimeDate(),
                    still.getEndTimeDate(),
                    stillHolder.layoutUsageBadge,
                    stillHolder.tvUsageBadgeText,
                    stillHolder.ivUsageBadgeIcon,
                    stillHolder.ivUsageBadgeExpand,
                    stillHolder.layoutMicroBreakdownContainer
            );

        } else if (holder instanceof SleepViewHolder) {
            // --------------- Handle sleep items ---------------
            SleepSession sleep = (SleepSession) item;
            SleepViewHolder sleepHolder = (SleepViewHolder) holder;

            sleepHolder.itemTitle.setText("Sleeping");
            sleepHolder.itemTitle.setTextColor(ContextCompat.getColor(sleepHolder.itemView.getContext(), R.color.journal_ink));
            sleepHolder.itemAddress.setVisibility(View.GONE);
            sleepHolder.itemCategory.setVisibility(View.GONE);

            // Time range and duration
            sleepHolder.itemTimeRange.setText(UiFormatters.timeOnly(sleep.getStartTimeDate()) + " — " +
                    UiFormatters.timeOnly(sleep.getEndTimeDate()));

            sleepHolder.itemDuration.setText(UiFormatters.duration(sleep.getStartTimeDate(), sleep.getEndTimeDate()));

            // Colors and icon
            int sleepColor = ContextCompat.getColor(sleepHolder.itemView.getContext(), R.color.journal_accent);
            sleepHolder.itemIcon.setImageResource(R.drawable.hotel);
            sleepHolder.itemIcon.setColorFilter(sleepColor);
            sleepHolder.iconContainer.setCardBackgroundColor(ContextCompat.getColor(sleepHolder.itemView.getContext(), R.color.journal_wash));

            if (sleepHolder.lineDot.getBackground() != null) {
                DrawableCompat.setTint(sleepHolder.lineDot.getBackground().mutate(), sleepColor);
            }
            
            if (sleepHolder.editBtn != null) {
                sleepHolder.editBtn.setVisibility(View.VISIBLE);
                sleepHolder.editBtn.setOnClickListener(v -> {
                    if (editButtonClickListener != null) editButtonClickListener.onSleepEditButtonClick(sleep);
                });
            }

        } else {
            // --------------- Handle movement items ---------------
            MovementActivity movement = (MovementActivity) item;
            MovementViewHolder movementHolder = (MovementViewHolder) holder;

            // Name
            String type = "Movement";
            if (movement.getActivityTypeName() != null) type = movement.getActivityTypeName();
            movementHolder.itemTitle.setText(type);
            movementHolder.itemTitle.setTextColor(ContextCompat.getColor(movementHolder.itemView.getContext(), R.color.journal_ink));

            // Time range and duration
            movementHolder.itemTimeRange.setText(UiFormatters.timeOnly(movement.getStartTimeDate()) + " — " +
                    UiFormatters.timeOnly(movement.getEndTimeDate()));

            movementHolder.itemDuration.setText(UiFormatters.duration(movement.getStartTimeDate(), movement.getEndTimeDate()));

            // Get movement color and icon
            int[] colorAndIcon = getMovementColorAndIcon(type.toLowerCase());
            int colorRes = colorAndIcon[0];
            int iconRes = colorAndIcon[1];

            // Color and icon
            int movementColor = ContextCompat.getColor(movementHolder.itemView.getContext(), colorRes);
            if (movementHolder.lineDot.getBackground() != null) {
                DrawableCompat.setTint(movementHolder.lineDot.getBackground().mutate(), movementColor);
            }
            movementHolder.itemIcon.setImageResource(iconRes);
            movementHolder.itemIcon.setColorFilter(movementColor);
            movementHolder.iconContainer.setCardBackgroundColor((movementColor & 0x20FFFFFF) | 0x15000000);

            movementHolder.editBtn.setOnClickListener(v -> {
                if (editButtonClickListener != null) editButtonClickListener.onMovementEditButtonClick(movement);
            });

            // Usage Badge & Breakdown Setup for Movement
            String itemKey = "movement_" + movement.getId();
            usageBadgeHelper.bindUsageBadgeAndBreakdown(
                    movementHolder.itemView.getContext(),
                    itemKey,
                    movement.getStartTimeDate(),
                    movement.getEndTimeDate(),
                    movementHolder.layoutUsageBadge,
                    movementHolder.tvUsageBadgeText,
                    movementHolder.ivUsageBadgeIcon,
                    movementHolder.ivUsageBadgeExpand,
                    movementHolder.layoutMicroBreakdownContainer
            );

            // Handle nested stops
            movementHolder.stopsContainer.removeAllViews();
            if (movement.getStops() != null && !movement.getStops().isEmpty()) {
                movementHolder.stopsContainer.setVisibility(View.VISIBLE);
                LayoutInflater inflater = LayoutInflater.from(movementHolder.itemView.getContext());
                for (StillLocation stop : movement.getStops()) {
                    View stopView = inflater.inflate(R.layout.item_nested_stop, movementHolder.stopsContainer, false);

                    TextView stopTitle = stopView.findViewById(R.id.stopTitle);
                    TextView stopDuration = stopView.findViewById(R.id.stopDuration);
                    TextView stopTimeRange = stopView.findViewById(R.id.stopTimeRange);
                    ImageView stopIcon = stopView.findViewById(R.id.stopIcon);
                    View btnLabelStop = stopView.findViewById(R.id.btnLabelStop);
                    TextView stopAddress = stopView.findViewById(R.id.stopAddress);
                    TextView stopCategory = stopView.findViewById(R.id.itemCategory);

                    // Name
                    String sTitle = "Stationary";
                    if (stop.getPlaceName() != null) sTitle = stop.getPlaceName();
                    stopTitle.setText(sTitle);

                    // Address
                    if (stop.getPlaceAddress() != null && !stop.getPlaceAddress().isEmpty()) {
                        stopAddress.setText(stop.getPlaceAddress());
                        stopAddress.setVisibility(View.VISIBLE);
                    } else {
                        stopAddress.setVisibility(View.GONE);
                    }

                    // Category
                    if (stop.getCategory() != null && !stop.getCategory().isEmpty()) {
                        stopCategory.setText(category(stop.getCategory()));
                        stopCategory.setVisibility(View.VISIBLE);
                    } else {
                        stopCategory.setVisibility(View.GONE);
                    }

                    // Time range and duration
                    stopDuration.setText(UiFormatters.duration(stop.getStartTimeDate(), stop.getEndTimeDate()));
                    stopTimeRange.setText(UiFormatters.timeOnly(stop.getStartTimeDate()) + " — " + UiFormatters.timeOnly(stop.getEndTimeDate()));

                    // Icon
                    int stopIconXml = R.drawable.ic_still;
                    if (stop.getIcon() != null) {
                        stopIconXml = getStillIconRes(stop);
                    }
                    stopIcon.setImageResource(stopIconXml);

                    // Color
                    int stopColor = getStillColor(stop, stopView.getContext());
                    stopTitle.setTextColor(stopColor);
                    stopIcon.setColorFilter(stopColor);

                    // Listeners
                    stopView.setOnClickListener(v -> {
                        if (clickListener != null) clickListener.onItemClick(stop);
                    });

                    btnLabelStop.setOnClickListener(v -> {
                        if (editButtonClickListener != null) editButtonClickListener.onStillEditButtonClick(stop);
                    });

                    // Stop Usage Badge & Breakdown
                    LinearLayout layoutUsageBadge = stopView.findViewById(R.id.layoutUsageBadge);
                    TextView tvUsageBadgeText = stopView.findViewById(R.id.tvUsageBadgeText);
                    ImageView ivUsageBadgeIcon = stopView.findViewById(R.id.ivUsageBadgeIcon);
                    ImageView ivUsageBadgeExpand = stopView.findViewById(R.id.ivUsageBadgeExpand);
                    FrameLayout layoutMicroBreakdown = stopView.findViewById(R.id.layoutMicroBreakdownContainer);

                    String stopKey = "stop_" + stop.getId();
                    usageBadgeHelper.bindUsageBadgeAndBreakdown(
                            stopView.getContext(),
                            stopKey,
                            stop.getStartTimeDate(),
                            stop.getEndTimeDate(),
                            layoutUsageBadge,
                            tvUsageBadgeText,
                            ivUsageBadgeIcon,
                            ivUsageBadgeExpand,
                            layoutMicroBreakdown
                    );

                    movementHolder.stopsContainer.addView(stopView);
                }
            } else {
                movementHolder.stopsContainer.setVisibility(View.GONE);
            }
        }
    }

    static class StillViewHolder extends RecyclerView.ViewHolder {
        TextView itemTitle, itemTimeRange, itemDuration, itemAddress, itemCategory;
        View lineDot;
        ImageView itemIcon;
        Button editBtn;
        CardView iconContainer;

        // Usage badge and breakdown
        LinearLayout layoutUsageBadge;
        TextView tvUsageBadgeText;
        ImageView ivUsageBadgeIcon;
        ImageView ivUsageBadgeExpand;
        FrameLayout layoutMicroBreakdownContainer;

        StillViewHolder(@NonNull View itemView) {
            super(itemView);
            itemTitle = itemView.findViewById(R.id.itemTitle);
            itemTimeRange = itemView.findViewById(R.id.itemTimeRange);
            itemDuration = itemView.findViewById(R.id.itemDuration);
            lineDot = itemView.findViewById(R.id.lineDot);
            itemIcon = itemView.findViewById(R.id.itemIcon);
            editBtn = itemView.findViewById(R.id.editBtn);
            itemAddress = itemView.findViewById(R.id.itemAddress);
            itemCategory = itemView.findViewById(R.id.itemCategory);
            iconContainer = itemView.findViewById(R.id.iconContainer);

            layoutUsageBadge = itemView.findViewById(R.id.layoutUsageBadge);
            tvUsageBadgeText = itemView.findViewById(R.id.tvUsageBadgeText);
            ivUsageBadgeIcon = itemView.findViewById(R.id.ivUsageBadgeIcon);
            ivUsageBadgeExpand = itemView.findViewById(R.id.ivUsageBadgeExpand);
            layoutMicroBreakdownContainer = itemView.findViewById(R.id.layoutMicroBreakdownContainer);
        }
    }

    static class MovementViewHolder extends RecyclerView.ViewHolder {
        TextView itemTitle;
        TextView itemTimeRange;
        TextView itemDuration;
        View lineDot;
        Button editBtn;
        ImageView itemIcon;
        LinearLayout stopsContainer;
        CardView iconContainer;

        // Usage badge and breakdown
        LinearLayout layoutUsageBadge;
        TextView tvUsageBadgeText;
        ImageView ivUsageBadgeIcon;
        ImageView ivUsageBadgeExpand;
        FrameLayout layoutMicroBreakdownContainer;

        MovementViewHolder(@NonNull View itemView) {
            super(itemView);
            itemTitle = itemView.findViewById(R.id.itemTitle);
            itemTimeRange = itemView.findViewById(R.id.itemTimeRange);
            itemDuration = itemView.findViewById(R.id.itemDuration);
            lineDot = itemView.findViewById(R.id.lineDot);
            editBtn = itemView.findViewById(R.id.editBtn);
            itemIcon = itemView.findViewById(R.id.itemIcon);
            stopsContainer = itemView.findViewById(R.id.stopsContainer);
            iconContainer = itemView.findViewById(R.id.iconContainer);

            layoutUsageBadge = itemView.findViewById(R.id.layoutUsageBadge);
            tvUsageBadgeText = itemView.findViewById(R.id.tvUsageBadgeText);
            ivUsageBadgeIcon = itemView.findViewById(R.id.ivUsageBadgeIcon);
            ivUsageBadgeExpand = itemView.findViewById(R.id.ivUsageBadgeExpand);
            layoutMicroBreakdownContainer = itemView.findViewById(R.id.layoutMicroBreakdownContainer);
        }
    }

    static class SleepViewHolder extends RecyclerView.ViewHolder {
        TextView itemTitle, itemTimeRange, itemDuration, itemAddress, itemCategory;
        View lineDot;
        ImageView itemIcon;
        Button editBtn;
        CardView iconContainer;

        SleepViewHolder(@NonNull View itemView) {
            super(itemView);
            itemTitle = itemView.findViewById(R.id.itemTitle);
            itemTimeRange = itemView.findViewById(R.id.itemTimeRange);
            itemDuration = itemView.findViewById(R.id.itemDuration);
            lineDot = itemView.findViewById(R.id.lineDot);
            itemIcon = itemView.findViewById(R.id.itemIcon);
            editBtn = itemView.findViewById(R.id.editBtn);
            itemAddress = itemView.findViewById(R.id.itemAddress);
            itemCategory = itemView.findViewById(R.id.itemCategory);
            iconContainer = itemView.findViewById(R.id.iconContainer);
        }
    }
}
