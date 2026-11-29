package com.trace.memory.data;

import com.trace.data.db.ActivityDatabase;
import com.trace.memory.engine.TripDetector;
import java.util.List;

public final class TravelRepository extends JournalQueries {
    public TravelRepository(ActivityDatabase db){super(db);}
    public TravelJournal requireTrip(long id) {
        TravelJournal t=db.journalDao().trip(id);
        if(t==null || t.status.equals("rejected")) throw new IllegalArgumentException("This travel journal is unavailable.");
        return t;
    }
    public long saveTrip(long id,String title,String notes,String destination,long start,long end) {
        MemoryRepository.range(start,end);
        return db.runInTransaction(()->{
            TravelJournal t=id==0?new TravelJournal():requireTrip(id);
            t.title=MemoryRepository.title(title);t.notes=notes;t.destination=destination;t.startTime=start;t.endTime=end;
            t.updated=System.currentTimeMillis();t.status="confirmed";
            if(id==0) t.id=db.journalDao().insert(t); else db.journalDao().update(t);
            execute("UPDATE experiences SET tripId=NULL WHERE tripId=? AND tripLocked=0 AND (startTime>? OR endTime<?)",t.id,end,start);
            assign(start,end+1);
            return t.id;
        });
    }
    public void suggest(TripDetector.Candidate c) {
        if(number("SELECT count(*) FROM trips WHERE status IN ('confirmed','rejected') AND endTime>=? AND startTime<=?",c.start,c.end)>0)return;
        String key="stay/"+c.first;
        long existing=number("SELECT id FROM trips WHERE status='suggested' AND (originKey=? OR (endTime>=? AND startTime<=?)) ORDER BY startTime LIMIT 1",key,c.start,c.end);
        TravelJournal t=existing==0?new TravelJournal():db.journalDao().trip(existing);
        if(existing!=0 && t.startTime<=c.start && t.endTime>=c.end)return;
        if(existing==0) {t.startTime=c.start;t.endTime=c.end;t.originKey=key;t.title=c.destination==null?"Time away":"Visit to "+c.destination;t.destination=c.destination;t.status="suggested";}
        else {t.startTime=Math.min(t.startTime,c.start);t.endTime=Math.max(t.endTime,c.end);}
        t.updated=System.currentTimeMillis();
        if(existing==0)db.journalDao().insert(t);else db.journalDao().update(t);
    }
    /** Overlapping confirmed journals need a user choice. Never replace a manual assignment. */
    public void assign(long from,long until) {
        String matches=" FROM trips t WHERE t.status='confirmed' AND experiences.startTime>=t.startTime AND experiences.startTime<=t.endTime";
        execute("UPDATE experiences SET tripId=(SELECT id"+matches+") WHERE hidden=0 AND tripId IS NULL AND tripLocked=0 AND startTime>=? AND startTime<? AND (SELECT count(*)"+matches+")=1",from,until);
    }
    public List<TravelJournal> list(int offset) {
        return rows("SELECT id FROM trips WHERE status<>'rejected' ORDER BY startTime DESC,id DESC LIMIT ? OFFSET ?",c->db.journalDao().trip(c.getLong(0)),PAGE_SIZE+1,offset);
    }
    public int count(TravelJournal t) {
        return (int)(t.status.equals("suggested")?number("SELECT count(*) FROM experiences WHERE hidden=0 AND startTime BETWEEN ? AND ?",t.startTime,t.endTime):
                number("SELECT count(*) FROM experiences WHERE hidden=0 AND tripId=?",t.id));
    }
    public String cover(TravelJournal t) {
        if(t.coverUri!=null)return t.coverUri;
        return string("SELECT m.uri FROM memory_items m JOIN experiences e ON m.experienceId=e.id WHERE e.tripId=? AND e.hidden=0 AND m.kind='image' ORDER BY m.capturedAt LIMIT 1",t.id);
    }
    public void confirm(long id) {db.runInTransaction(()->{TravelJournal t=requireTrip(id);saveTrip(id,t.title,t.notes,t.destination,t.startTime,t.endTime);});}
    public void reject(long id) {db.runInTransaction(()->execute("UPDATE trips SET status='rejected' WHERE id=? AND status='suggested'",id));}
    public void merge(long keep,long other) {
        if(keep==other)throw new IllegalArgumentException("Choose another journal.");
        db.runInTransaction(()->{
            TravelJournal a=requireTrip(keep),b=requireTrip(other);
            execute("UPDATE experiences SET tripId=? WHERE tripId=?",keep,other);
            execute("UPDATE trips SET status='rejected' WHERE id=?",other);
            String dest=a.destination;
            if(b.destination!=null&&!b.destination.isEmpty()&&!b.destination.equals(dest)) dest=dest==null||dest.isEmpty()?b.destination:dest+" · "+b.destination;
            if(a.coverUri==null)execute("UPDATE trips SET coverUri=? WHERE id=?",b.coverUri,keep);
            saveTrip(keep,a.title,MemoryRepository.join(a.notes,b.notes),dest,Math.min(a.startTime,b.startTime),Math.max(a.endTime,b.endTime));
        });
    }
    public long split(long id,long at,String title) {
        return db.runInTransaction(()->{
            TravelJournal t=requireTrip(id);
            if(at<=t.startTime||at>=t.endTime)throw new IllegalArgumentException("Choose a time inside this trip.");
            long end=t.endTime;
            execute("UPDATE trips SET status='confirmed',endTime=? WHERE id=?",at-1,id);
            long second=saveTrip(0,title,null,t.destination,at,end);
            execute("UPDATE experiences SET tripId=? WHERE tripId=? AND startTime>=?",second,id,at);
            assign(t.startTime,end+1);return second;
        });
    }
}
