package com.trace.memory;

import android.content.Context;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.trace.data.db.ActivityDatabase;
import com.trace.data.model.StillLocation;
import com.trace.memory.data.*;
import com.trace.memory.engine.*;
import org.junit.*;
import org.junit.runner.RunWith;
import java.util.Date;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class JournalEngineTest {
    ActivityDatabase db; ExperienceEngine engine; MemoryRepository repo;
    long start=1700053200000L;
    @Before public void open(){Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();db=Room.inMemoryDatabaseBuilder(c,ActivityDatabase.class).addCallback(CaptureQueue.CALLBACK).build();engine=new ExperienceEngine(db,new EpisodeGrouper.Rules());repo=new MemoryRepository(db);}
    @After public void close(){db.close();}
    private long capture(){StillLocation s=new StillLocation();s.setStartTimeDate(new Date(start));s.setEndTimeDate(new Date(start+3600000));s.setPlaceName("Test visit");db.activityDao().insertStillLocation(s);engine.processNext(start+4000000);return repo.number("SELECT id FROM experiences WHERE hidden=0");}
    @Test public void repeatEditAndDeletePreserveRawHistory(){long id=capture();assertTrue(id>0);
        repo.save(id,"My own words","Remembered","Visit",start,start+3600000);
        db.activityDao().updateStillEndTime(1,new Date(start+3900000));engine.processNext(start+4000000);
        assertEquals("My own words",repo.require(id).title);assertEquals(1,repo.number("SELECT count(*) FROM experiences WHERE hidden=0"));
        repo.delete(id);db.activityDao().updateStillEndTime(1,new Date(start+4000000));engine.processNext(start+4000000);
        assertEquals(0,repo.number("SELECT count(*) FROM experiences WHERE hidden=0"));assertNotNull(db.activityDao().getStillLocationById(1));}
    @Test public void manualMediaDecisionsSurviveRescan(){long id=capture();String uri="content://test/1";
        assertEquals(id,repo.suggest(start+100,null,null));
        long asset=repo.addItem(id,"image",null,uri,start+100,true);repo.addItem(id,"image",null,uri,start+100,true);
        assertEquals(1,db.journalDao().items(id).size());repo.removeItem(asset);repo.addItem(id,"image",null,uri,start+100,true);
        assertTrue(db.journalDao().items(id).isEmpty());repo.addItem(id,"image",null,uri,start+100,false);assertEquals(1,db.journalDao().items(id).size());}
    @Test public void overnightVisitUsesActiveTrackerAndLeavesStaleRecordsAlone() {
        long midnight=JournalDates.next(start), began=midnight-3600000, morning=midnight+7200000;
        db.runInTransaction(()->{
            repo.execute("INSERT INTO still_locations(id,startTimeDate,isStop,lat,lng) VALUES(1,?,0,10,12)",began);
            repo.execute("INSERT INTO still_locations(id,startTimeDate,isStop,lat,lng) VALUES(2,?,0,20,24)",began);
        });
        ExperienceEngine live=new ExperienceEngine(db,new EpisodeGrouper.Rules(),java.util.Collections.singleton(1L),java.util.Collections.emptySet());
        live.processNext(morning);
        assertEquals(1,repo.number("SELECT count(*) FROM experiences WHERE hidden=0"));
        assertEquals(morning,repo.number("SELECT endTime FROM experiences WHERE hidden=0"));
        assertEquals(0,repo.number("SELECT count(*) FROM experience_visits WHERE visitId=2"));
    }
    @Test public void splitAndMergeRetainNotes(){long id=capture();repo.addItem(id,"note","Second part",null,start+3000000,false);
        long second=repo.split(id,start+2000000,"Later");assertEquals(1,db.journalDao().items(second).size());
        repo.merge(id,second);assertEquals("Second part",db.journalDao().items(id).get(0).body);}
}
