package com.trace.memory;

import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DiscoveryTest {
    @Test public void timelineCursorHandlesTiedDatesAndLaterInserts() {
        ActivityDatabase db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().getTargetContext(),ActivityDatabase.class).build();
        try {
            MemoryRepository repo = new MemoryRepository(db);
            for (int i=0; i<35; i++) repo.save(0,"Entry "+i,null,"Memory",200,200);
            for (boolean oldest : new boolean[]{false,true}) {
                JournalQueries.Filter filter = new JournalQueries.Filter();
                filter.from = 100; filter.until = 301; filter.oldestFirst = oldest;
                java.util.List<JournalQueries.Card> first = repo.cards(filter);
                JournalQueries.Card last = first.get(JournalQueries.PAGE_SIZE-1);
                filter.afterStart = last.start; filter.afterId = last.id;
                repo.save(0,"Inserted on earlier page",null,"Memory",oldest?100:300,oldest?100:300);
                java.util.List<JournalQueries.Card> next = repo.cards(filter);
                assertEquals(oldest?6:5,next.size());
                for (JournalQueries.Card c : next)
                    for (int i=0; i<JournalQueries.PAGE_SIZE; i++) assertNotEquals(first.get(i).id,c.id);
            }
        } finally { db.close(); }
    }

    @Test public void searchMatchesNotesAndNonHierarchicalMemberships(){
        ActivityDatabase db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().getTargetContext(),ActivityDatabase.class).build();
        try{
            MemoryRepository mem=new MemoryRepository(db);DiscoveryRepository archive=new DiscoveryRepository(db);
            long id=mem.save(0,"Sunday",null,"Memory",100,200);mem.addItem(id,"note","A lighthouse on the headland",null,120,false);
            long chapter=archive.saveGroup(0,"Chapter","Summer",90,160),collection=archive.saveGroup(0,"Collection","Coast",0,0);
            archive.member(collection,id,true);
            for(String term:new String[]{"lighthouse","Summer","Coast"}){JournalQueries.Filter f=new JournalQueries.Filter();f.text=term;
                assertEquals(id,archive.cards(f).get(0).id);}
            assertEquals(2,archive.memberships(id).size());JournalQueries.Filter onlyChapter=new JournalQueries.Filter();onlyChapter.group=chapter;
            assertEquals(1,archive.cards(onlyChapter).size());archive.member(collection,id,false);assertEquals(1,archive.memberships(id).size());
        }finally{db.close();}
    }
}
