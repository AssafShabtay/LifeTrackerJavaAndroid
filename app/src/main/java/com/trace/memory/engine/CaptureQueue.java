package com.trace.memory.engine;

import androidx.annotation.NonNull;
import androidx.room.RoomDatabase;
import androidx.room.migration.AutoMigrationSpec;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** A durable journal of changed UTC days, committed atomically with the raw observation. */
public final class CaptureQueue {
    public static final long DAY = 86_400_000L;
    private static final String[] SOURCES = {"still_locations", "movement_activities"};

    private CaptureQueue() {}

    public static final RoomDatabase.Callback CALLBACK = new RoomDatabase.Callback() {
        @Override public void onOpen(@NonNull SupportSQLiteDatabase db) {
            install(db);
        }
    };

    public static final class Upgrade implements AutoMigrationSpec {
        @Override public void onPostMigrate(@NonNull SupportSQLiteDatabase db) {
            install(db);
            for (String source : SOURCES) {
                db.execSQL("INSERT OR IGNORE INTO capture_days SELECT DISTINCT startTimeDate / " + DAY +
                        " FROM " + source + " WHERE startTimeDate IS NOT NULL");
            }
        }
    }

    private static void install(SupportSQLiteDatabase db) {
        for (String source : SOURCES) {
            trigger(db, source, "INSERT", enqueue("NEW"));
            trigger(db, source, "UPDATE", enqueue("OLD") + enqueue("NEW"));
            trigger(db, source, "DELETE", enqueue("OLD"));
        }
    }

    private static String enqueue(String row) {
        String bucket = row + ".startTimeDate / " + DAY;
        return "INSERT INTO capture_days(bucket) SELECT " + bucket + " WHERE " + row +
                ".startTimeDate IS NOT NULL AND NOT EXISTS (SELECT 1 FROM capture_days WHERE bucket=" + bucket + "); ";
    }

    private static void trigger(SupportSQLiteDatabase db, String table, String event, String body) {
        db.execSQL("CREATE TRIGGER IF NOT EXISTS journal_" + table + "_" + event + " AFTER " +
                event + " ON " + table + " BEGIN " + body + " END");
    }
}
