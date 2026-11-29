package com.trace.memory;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.engine.CaptureQueue;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.InputStream;
import java.util.Scanner;
import java.util.UUID;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class JournalMigrationTest {
    @Test public void upgradesVersionFourWithHistory() throws Exception { verify(4); }
    @Test public void upgradesVersionFiveWithHistory() throws Exception { verify(5); }

    @Test public void upgradesVersionSixWithEditedExperience() throws Exception { verify(6); }
    @Test public void upgradesVersionSevenWithEditedExperience() throws Exception { verify(7); }

    private void verify(int version) throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "migration-" + UUID.randomUUID();
        try {
            String asset = "com.trace.data.db.ActivityDatabase/" + version + ".json";
            JSONObject schema;
            try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(asset);
                 Scanner scanner = new Scanner(input, "UTF-8").useDelimiter("\\A")) {
                schema = new JSONObject(scanner.next()).getJSONObject("database");
            }
            try (SQLiteDatabase old = target.openOrCreateDatabase(name, 0, null)) {
                JSONArray entities = schema.getJSONArray("entities");
                for (int i = 0; i < entities.length(); i++) {
                    JSONObject entity = entities.getJSONObject(i);
                    String table = entity.getString("tableName");
                    old.execSQL(entity.getString("createSql").replace("${TABLE_NAME}", table));
                    JSONArray indices = entity.optJSONArray("indices");
                    if (indices != null) for (int n = 0; n < indices.length(); n++)
                        old.execSQL(indices.getJSONObject(n).getString("createSql").replace("${TABLE_NAME}", table));
                }
                old.execSQL("INSERT INTO places(id,name,lat,lng) VALUES(3,'Saved place',4,5)");
                old.execSQL("INSERT INTO still_locations(id,placeId,isStop,startTimeDate,endTimeDate) VALUES(7,3,0,1000,1500)");
                old.execSQL("INSERT INTO movement_activities(id,startTimeDate,endTimeDate) VALUES(9,1600,2000)");
                old.execSQL("INSERT INTO route_points(movementActivityId,lat,lng,timestamp) VALUES(9,4,5,1800)");
                if (version >= 5) old.execSQL("INSERT INTO sleep_session(startTime,endTime) VALUES(6,7)");
                if (version >= 6) {
                    old.execSQL("INSERT INTO experiences(id,title,source,category,startTime,endTime,created,updated,confirmed,customized,hidden,tripLocked) VALUES(1,'My title','capture','Visit',1000,1500,1000,1600,1,1,0,0)");
                    old.execSQL("INSERT INTO experience_visits(visitId,experienceId) VALUES(7,1)");
                    old.execSQL("INSERT INTO capture_days(bucket) VALUES(0)");
                }
                old.setVersion(version);
            }
            ActivityDatabase fresh = Room.databaseBuilder(target, ActivityDatabase.class, name)
                    .addMigrations(ActivityDatabase.FROM_4_TO_5).addCallback(CaptureQueue.CALLBACK).build();
            try {
                assertEquals(Long.valueOf(3), fresh.activityDao().getStillLocationById(7).getPlaceId());
                assertEquals(1, fresh.activityDao().getRoutePointsForMovement(9).size());
                assertEquals(Long.valueOf(0), fresh.journalDao().nextBucket());
                try (Cursor c = fresh.query("SELECT count(*) FROM sleep_session", null)) {
                    assertTrue(c.moveToFirst());
                    assertEquals(version >= 5 ? 1 : 0, c.getInt(0));
                }
                if (version >= 6) {
                    assertEquals("My title", fresh.journalDao().experience(1).title);
                    assertTrue(fresh.journalDao().experience(1).customized);
                    try (Cursor c = fresh.query("SELECT visitId FROM experience_visits WHERE experienceId=1",null)) {
                        assertTrue(c.moveToFirst()); assertEquals(7,c.getInt(0));
                    }
                }
                fresh.journalDao().finish(0);
                fresh.activityDao().deleteStillLocation(7);
                assertEquals(Long.valueOf(0), fresh.journalDao().nextBucket());
            } finally { fresh.close(); }
        } finally {
            target.deleteDatabase(name);
        }
    }
}
