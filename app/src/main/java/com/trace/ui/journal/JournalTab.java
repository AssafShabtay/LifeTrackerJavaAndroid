package com.trace.ui.journal;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.trace.R;
import com.trace.ui.home.HomeFragment;
import java.util.Date;

public final class JournalTab extends Fragment {
    public JournalTab() { super(R.layout.journal_tab); }

    public static JournalTab create(String page) {
        JournalTab tab = new JournalTab();
        tab.setArguments(JournalFragment.arguments(page, 0));
        return tab;
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        if (getChildFragmentManager().findFragmentById(R.id.journal_page_host) == null) {
            String page = requireArguments().getString("page", "");
            Fragment fragment;
            if ("timeline".equals(page)) {
                fragment = new HomeFragment();
                if (requireArguments().containsKey("day")) {
                    fragment.setArguments(requireArguments());
                }
            } else {
                fragment = JournalFragment.create(requireArguments());
            }
            getChildFragmentManager().beginTransaction().replace(R.id.journal_page_host, fragment).commitNow();
        }
    }

    public void openDay(long date) {
        Fragment current = getChildFragmentManager().findFragmentById(R.id.journal_page_host);
        if (current instanceof HomeFragment) {
            ((HomeFragment) current).setSelectedDate(new Date(date));
        } else {
            Bundle args = JournalFragment.arguments("timeline", 0);
            args.putLong("day", date);
            open(args);
        }
    }

    public void open(Bundle args) {
        String page = args.getString("page", "");
        Fragment fragment;
        if ("timeline".equals(page)) {
            fragment = new HomeFragment();
            fragment.setArguments(args);
        } else {
            fragment = JournalFragment.create(args);
        }
        getChildFragmentManager().beginTransaction().setReorderingAllowed(true)
                .setTransition(androidx.fragment.app.FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
                .replace(R.id.journal_page_host, fragment)
                .addToBackStack(null).commit();
    }
}
