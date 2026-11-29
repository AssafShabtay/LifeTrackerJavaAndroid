package com.trace;

import android.Manifest;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.trace.tracking.usage.UsageStatsHelper;
import com.trace.ui.journal.JournalTab;
import com.trace.util.PermissionManager;
import java.util.Date;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private static final int[] TABS = {R.id.journal_today, R.id.journal_timeline, R.id.journal_explore, R.id.journal_you};
    private static final String[] PAGES = {"today", "timeline", "explore", "you"};
    private BottomNavigationView navigation;
    private int selected;
    private OnBackPressedCallback homeBack;

    private PermissionManager permissionManager;
    private boolean isShowingRationaleDialog = false;

    private View permissionBlocker;
    private LinearProgressIndicator permissionProgressBar;
    private TextView permissionStepText;
    private TextView permissionTitle;
    private TextView permissionSubtitle;
    private ImageView permissionIcon;
    private Button permissionSkip;
    private Button permissionAction;

    private final ActivityResultLauncher<String[]> foregroundPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean isAllPermissionsGranted = true;
                for (Map.Entry<String, Boolean> entry : result.entrySet()) {
                    permissionManager.markPermissionRequested(entry.getKey());
                    if (!entry.getValue()) {
                        isAllPermissionsGranted = false;
                    }
                }

                if (!isAllPermissionsGranted && !isShowingRationaleDialog) {
                    handlePermissionDenied();
                }
                refreshPermissionUi();
            });

    @Override protected void onCreate(@Nullable Bundle state) {
        // Old saved fragments belong to layout containers that predate the journal.
        if (state != null && !state.containsKey("tab")) state = null;
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean light = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(light);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(light);
        setContentView(R.layout.journal_activity);
        View window = findViewById(R.id.journal_window);
        ViewCompat.setOnApplyWindowInsetsListener(window, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        permissionManager = new PermissionManager(this);
        permissionBlocker = findViewById(R.id.permission_blocker);
        permissionProgressBar = findViewById(R.id.permission_progress_bar);
        permissionStepText = findViewById(R.id.permission_step_text);
        permissionTitle = findViewById(R.id.permission_title);
        permissionSubtitle = findViewById(R.id.permission_subtitle);
        permissionIcon = findViewById(R.id.permission_icon);
        permissionSkip = findViewById(R.id.permission_skip);
        permissionAction = findViewById(R.id.permission_action);

        homeBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                JournalTab tab = currentTab();
                if (tab != null && tab.getChildFragmentManager().popBackStackImmediate()) return;
                navigation.setSelectedItemId(TABS[0]);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, homeBack);
        navigation = findViewById(R.id.journal_navigation);
        navigation.setOnItemSelectedListener(item -> {
            for (int i = 0; i < TABS.length; i++) if (item.getItemId() == TABS[i]) {
                select(i);
                return true;
            }
            return false;
        });
        navigation.setOnItemReselectedListener(item -> {
            JournalTab tab = currentTab();
            if (tab != null) tab.getChildFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        });
        selected = state == null ? 0 : Math.max(0, Math.min(state.getInt("tab"), TABS.length - 1));
        select(selected);
        navigation.getMenu().findItem(TABS[selected]).setChecked(true);

        refreshPermissionUi();
    }

    private void handlePermissionDenied() {
        if (permissionManager.shouldShowAnyPermissionRationale()) {
            isShowingRationaleDialog = true;
            permissionManager.showPermissionRationaleDialog(() -> {
                isShowingRationaleDialog = false;
                requestPermissions();
            }, () -> {
                isShowingRationaleDialog = false;
                permissionManager.showGoToSettingsDialog(permissionManager::openAppSettings, () -> {});
            });
        } else if (permissionManager.isAnyPermissionPermanentlyDenied()) {
            permissionManager.showGoToSettingsDialog(permissionManager::openAppSettings, () -> {});
        }
    }

    public void requestPermissions() {
        String[] foregroundPermissions = permissionManager.getRequiredPermissions();
        boolean hasForeground = true;
        for (String perm : foregroundPermissions) {
            if (!permissionManager.hasPermission(perm)) {
                hasForeground = false;
                break;
            }
        }
        if (!hasForeground) {
            foregroundPermissionLauncher.launch(foregroundPermissions);
        }
    }

    private void refreshPermissionUi() {
        if (permissionBlocker == null) return;
        boolean hasLocationAndSensors = permissionManager.hasAllPermissions();
        boolean hasUsageAccess = UsageStatsHelper.hasUsageAccessPermission(this) || permissionManager.isUsageAccessSkipped();
        boolean isFullyGranted = hasLocationAndSensors && hasUsageAccess;

        if (isFullyGranted) {
            permissionBlocker.setVisibility(View.GONE);
            if (navigation != null) navigation.setVisibility(View.VISIBLE);
            com.trace.memory.engine.CaptureControl.start(this);
        } else {
            permissionBlocker.setVisibility(View.VISIBLE);
            if (navigation != null) navigation.setVisibility(View.GONE);

            boolean permanent = permissionManager.isAnyPermissionPermanentlyDenied();
            if (permanent) {
                if (permissionProgressBar != null) permissionProgressBar.setVisibility(View.GONE);
                if (permissionStepText != null) permissionStepText.setVisibility(View.GONE);
                if (permissionTitle != null) permissionTitle.setText("Permissions Denied");
                if (permissionSubtitle != null) permissionSubtitle.setText("Permissions were denied permanently. Please enable them in Settings to continue.");
                if (permissionIcon != null) permissionIcon.setImageResource(android.R.drawable.ic_dialog_alert);
                if (permissionAction != null) {
                    permissionAction.setText("Open Settings");
                    permissionAction.setOnClickListener(v -> permissionManager.openAppSettings());
                }
                if (permissionSkip != null) permissionSkip.setVisibility(View.GONE);
            } else {
                updatePermissionStepUI();
            }
        }
    }

    private void updatePermissionStepUI() {
        if (permissionProgressBar != null) permissionProgressBar.setVisibility(View.VISIBLE);
        if (permissionStepText != null) permissionStepText.setVisibility(View.VISIBLE);

        boolean needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionManager.hasPermission(Manifest.permission.POST_NOTIFICATIONS);
        boolean needsLoc = !permissionManager.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION);
        boolean needsUsage = !UsageStatsHelper.hasUsageAccessPermission(this) && !permissionManager.isUsageAccessSkipped();

        int totalSteps = 0;
        if (needsNotif) totalSteps++;
        if (needsLoc) totalSteps++;
        if (needsUsage) totalSteps++;
        if (totalSteps == 0) totalSteps = 1;

        if (permissionProgressBar != null) permissionProgressBar.setMax(totalSteps);

        int currentStep = 1;
        if (needsNotif) {
            setupStep(currentStep, totalSteps, "Notifications",
                    "We need notifications to keep you updated on your timeline status.",
                    android.R.drawable.ic_dialog_info, false);
        } else if (needsLoc) {
            setupStep(currentStep, totalSteps, "Location Access",
                    "Trace needs location permissions to automatically track your daily movements and places.",
                    android.R.drawable.ic_menu_mylocation, false);
        } else if (needsUsage) {
            setupStep(currentStep, totalSteps, "App Usage Access",
                    "Trace can track your screen time and app usage statistics alongside location visits. This permission is optional.",
                    android.R.drawable.ic_menu_recent_history, true);
        }
    }

    private void setupStep(int currentStep, int totalSteps, String title, String subtitle, int iconRes, boolean isOptional) {
        if (permissionProgressBar != null) permissionProgressBar.setProgress(currentStep, true);
        if (permissionStepText != null) permissionStepText.setText("Step " + currentStep + " of " + totalSteps);
        if (permissionTitle != null) permissionTitle.setText(title);
        if (permissionSubtitle != null) permissionSubtitle.setText(subtitle);
        if (permissionIcon != null) permissionIcon.setImageResource(iconRes);

        if (permissionAction != null) {
            permissionAction.setText("Grant Access");
            if (isOptional) {
                permissionAction.setOnClickListener(v -> UsageStatsHelper.openUsageAccessSettings(this));
                if (permissionSkip != null) {
                    permissionSkip.setVisibility(View.VISIBLE);
                    permissionSkip.setOnClickListener(v -> {
                        permissionManager.setUsageAccessSkipped(true);
                        refreshPermissionUi();
                    });
                }
            } else {
                permissionAction.setOnClickListener(v -> requestPermissions());
                if (permissionSkip != null) {
                    permissionSkip.setVisibility(View.GONE);
                }
            }
        }
    }

    private void select(int index) {
        FragmentManager fm = getSupportFragmentManager();
        JournalTab tab = (JournalTab) fm.findFragmentByTag(PAGES[index]);
        FragmentTransaction tx = fm.beginTransaction().setReorderingAllowed(true);
        Fragment old = fm.getPrimaryNavigationFragment();
        if (old != null && old != tab) tx.hide(old).setMaxLifecycle(old, Lifecycle.State.CREATED);
        if (tab == null) {
            tab = JournalTab.create(PAGES[index]);
            tx.add(R.id.journal_tab_host, tab, PAGES[index]);
        } else tx.show(tab);
        tx.setMaxLifecycle(tab, Lifecycle.State.RESUMED).setPrimaryNavigationFragment(tab).commitNow();
        selected = index;
        homeBack.setEnabled(index != 0);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshPermissionUi();
    }

    public void showArchive() { navigation.setSelectedItemId(R.id.journal_you); }

    private JournalTab currentTab() {
        return (JournalTab) getSupportFragmentManager().getPrimaryNavigationFragment();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab", selected);
        super.onSaveInstanceState(state);
    }

    public void navigateToDate(Date date) {
        navigation.setSelectedItemId(R.id.journal_timeline);
        currentTab().openDay(date.getTime());
    }

    public void navigateToScreenTimeStatistics() { showArchive(); }
}
