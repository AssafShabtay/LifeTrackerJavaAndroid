package com.trace.memory;

import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.*;
import com.trace.memory.engine.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TravelRepositoryTest {
    @Test public void suggestionNeedsConfirmationAndManualAssociationsSurvive() {
        ActivityDatabase db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().getTargetContext(),ActivityDatabase.class).build();
        try{TravelRepository repo=new TravelRepository(db);MemoryRepository memories=new MemoryRepository(db);
            long e=memories.save(0,"Saved moment",null,"Memory",12000,20000);
            TripDetector.Candidate c=new TripDetector.Candidate();c.first=7;c.start=10000;c.end=90000;
            db.runInTransaction(()->{repo.suggest(c);repo.suggest(c);});
            assertNull(memories.require(e).tripId);long id=repo.number("SELECT id FROM trips");assertEquals(1,repo.number("SELECT count(*) FROM trips"));
            repo.reject(id);db.runInTransaction(()->repo.suggest(c));assertTrue(repo.list(0).isEmpty());
            long trip=repo.saveTrip(0,"My trip",null,null,10000,90000);assertEquals(Long.valueOf(trip),memories.require(e).tripId);
            long second=repo.split(trip,11000,"Later");assertEquals(Long.valueOf(second),memories.require(e).tripId);
            repo.merge(trip,second);assertEquals(Long.valueOf(trip),memories.require(e).tripId);
        }finally{db.close();}
    }
}
