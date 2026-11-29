package com.trace.data.db;
import com.trace.data.model.MovementActivity;
import com.trace.data.model.Place;
import com.trace.data.model.RoutePoint;
import com.trace.data.model.StillLocation;
import com.trace.data.model.SleepSession;

import android.content.Context;
import androidx.room.AutoMigration;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.annotation.NonNull;
import com.trace.memory.data.*;
import com.trace.memory.engine.CaptureQueue;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;

@Database(
        entities = {StillLocation.class, MovementActivity.class, Place.class, RoutePoint.class, SleepSession.class,
                TravelJournal.class, Experience.class, ExperienceVisit.class, ExperienceMovement.class, ExperiencePlace.class, MemoryItem.class, MemoryGroup.class, GroupEntry.class, MediaExclusion.class, CaptureDay.class, PlaceDetails.class, ImportReference.class},
        version = 8,
        autoMigrations = {@AutoMigration(from = 5, to = 6, spec = CaptureQueue.Upgrade.class), @AutoMigration(from = 6, to = 7), @AutoMigration(from = 7, to = 8)},
        exportSchema = true
)
@TypeConverters({Converters.class})
public abstract class ActivityDatabase extends RoomDatabase {

    public abstract JournalDao journalDao();
    public abstract ActivityDao activityDao();
    public abstract PlaceDao placeDao();
    public abstract SleepDao sleepDao();

    private static volatile ActivityDatabase INSTANCE;

    public static ActivityDatabase getDatabase(Context context) {
        if (INSTANCE == null) {
            synchronized (ActivityDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    ActivityDatabase.class,
                                    "activity_database"
                            )
                            .addMigrations(FROM_4_TO_5)
                            .addCallback(CaptureQueue.CALLBACK)
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    public static final Migration FROM_4_TO_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS sleep_session (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startTime INTEGER, endTime INTEGER)");
        }
    };

    public static synchronized void closeInstance() {
        if (INSTANCE != null) {
            if (INSTANCE.isOpen()) {
                INSTANCE.close();
            }
            INSTANCE = null;
        }
    }
}
