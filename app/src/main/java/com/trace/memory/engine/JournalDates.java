package com.trace.memory.engine;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class JournalDates {
    private JournalDates() {}

    public static long day(long time) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long shift(long time, int field, int amount) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        c.add(field, amount);
        return c.getTimeInMillis();
    }

    public static long next(long time) { return shift(day(time), Calendar.DATE, 1); }

    public static long periodStart(long time, int field) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(day(time));
        if (field == Calendar.YEAR) c.set(Calendar.MONTH, Calendar.JANUARY);
        if (field == Calendar.YEAR || field == Calendar.MONTH) c.set(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    public static String date(long time) { return DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(time)); }
    public static String clock(long time) { return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(time)); }
    public static String heading(long time) { return new SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(new Date(time)); }
    public static String span(long start, long end) {
        if (start == end) return clock(start);
        return clock(start) + " – " + (day(start) == day(end) ? "" : date(end) + " · ") + clock(end);
    }
}
