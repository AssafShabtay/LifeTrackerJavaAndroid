package com.trace.memory.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.engine.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LegacyHistoryImportTest {
    @Test public void legacyBackupRemapsCollidingIdsAndCanBeReadTwice()throws Exception {
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="source-"+UUID.randomUUID();
        ActivityDatabase target=Room.inMemoryDatabaseBuilder(ctx,ActivityDatabase.class).addCallback(CaptureQueue.CALLBACK).build();
        try {
            JSONObject schema;
            try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("com.trace.data.db.ActivityDatabase/4.json");
                Scanner s=new Scanner(in,"UTF-8").useDelimiter("\\A")){schema=new JSONObject(s.next()).getJSONObject("database");}
            try(SQLiteDatabase old=ctx.openOrCreateDatabase(name,0,null)){
                JSONArray entities=schema.getJSONArray("entities");
                for(int i=0;i<entities.length();i++){JSONObject e=entities.getJSONObject(i);old.execSQL(e.getString("createSql").replace("${TABLE_NAME}",e.getString("tableName")));}
                JSONArray setup=schema.getJSONArray("setupQueries");for(int i=0;i<setup.length();i++)old.execSQL(setup.getString(i));
                old.execSQL("INSERT INTO places(id,name,lat,lng) VALUES(1,'Saved stop',10,12)");
                old.execSQL("INSERT INTO still_locations(id,placeId,isStop,startTimeDate,endTimeDate) VALUES(1,1,0,10000,900000)");
                old.execSQL("INSERT INTO movement_activities(id,startTimeDate,endTimeDate,activityTypeName) VALUES(1,1000000,1500000,'Walking')");
                old.execSQL("INSERT INTO route_points(movementActivityId,lat,lng,timestamp) VALUES(1,10,13,1400000)");
                old.setVersion(4);
            }
            JournalSql sql=new JournalSql(target);
            target.runInTransaction(()->sql.execute("INSERT INTO places(id,name,lat,lng) VALUES(1,'Existing place',1,2)"));
            LegacyHistoryImport importer=new LegacyHistoryImport(ctx,target);
            assertEquals(4,importer.readCopy(ctx.getDatabasePath(name),"fixture"));
            assertEquals(0,importer.readCopy(ctx.getDatabasePath(name),"fixture"));
            assertEquals(0,importer.readCopy(ctx.getDatabasePath(name),"another-copy"));
            assertEquals("Existing place",target.placeDao().getPlaceById(1).getName());
            assertEquals("Saved stop",sql.string("SELECT p.name FROM still_locations s JOIN places p ON s.placeId=p.id"));
            assertEquals(1,sql.number("SELECT count(*) FROM route_points"));
            new ExperienceEngine(target,new EpisodeGrouper.Rules()).processNext(2000000);assertTrue(sql.number("SELECT count(*) FROM experiences WHERE hidden=0")>0);
        }finally{target.close();ctx.deleteDatabase(name);}
    }
}
