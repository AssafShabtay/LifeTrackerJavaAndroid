package com.trace.memory.data;

import com.trace.data.db.ActivityDatabase;
import java.util.List;

public final class DiscoveryRepository extends JournalQueries {
    public DiscoveryRepository(ActivityDatabase db){super(db);}
    public long saveGroup(long id,String kind,String title,long from,long end) {
        if(!"Chapter".equals(kind)&&!"Collection".equals(kind)) throw new IllegalArgumentException("Choose a chapter or a collection.");
        if("Chapter".equals(kind))MemoryRepository.range(from,end);
        return db.runInTransaction(()->{
            MemoryGroup group=id==0?new MemoryGroup():db.journalDao().group(id);
            if(group==null)throw new IllegalArgumentException("This collection is unavailable.");
            group.kind=kind;group.title=MemoryRepository.title(title);
            group.startTime="Chapter".equals(kind)?from:null;group.endTime="Chapter".equals(kind)?end:null;
            if(id==0)return db.journalDao().insert(group);
            db.journalDao().update(group);return id;
        });
    }
    public List<Choice> groups(String kind,int offset) {
        return choices("SELECT id,title FROM memory_groups WHERE kind=? ORDER BY coalesce(startTime,id) DESC,id DESC LIMIT ? OFFSET ?",kind,PAGE_SIZE+1,offset);
    }
    public List<Choice> groupTrips(long id) {
        return choices("SELECT DISTINCT t.id,t.title FROM trips t JOIN memory_groups g ON g.id=? WHERE t.status='confirmed' AND ((g.kind='Chapter' AND t.startTime<=g.endTime AND t.endTime>=g.startTime) OR EXISTS(SELECT 1 FROM experiences e JOIN group_entries x ON e.id=x.experienceId WHERE x.groupId=g.id AND e.tripId=t.id AND e.hidden=0)) ORDER BY t.startTime DESC",id);
    }
    public List<Choice> forgotten(long before,int limit,int offset) {
        return choices("SELECT p.id,"+PLACE_LABEL+" FROM places p JOIN "+LOCATIONS+" l ON l.placeId=p.id JOIN experiences e ON e.id=l.experienceId WHERE e.hidden=0 GROUP BY p.id HAVING max(e.endTime)<? AND NOT EXISTS(SELECT 1 FROM still_locations s WHERE s.placeId=p.id AND coalesce(s.endTimeDate,s.startTimeDate)>=?) ORDER BY max(e.endTime) DESC LIMIT ? OFFSET ?",before,before,limit,offset);
    }
    public String label(long place) {return string("SELECT "+PLACE_LABEL+" FROM places p WHERE p.id=?",place);}
    public void member(long group,long experience,boolean include) {
        db.runInTransaction(()->{
            if(include)execute("INSERT OR IGNORE INTO group_entries(groupId,experienceId) VALUES(?,?)",group,experience);
            else execute("DELETE FROM group_entries WHERE groupId=? AND experienceId=?",group,experience);
            new MemoryRepository(db).lock(experience);
        });
    }
    public void label(long id,String field,String text) {
        if(!field.equals("label")&&!field.equals("city")&&!field.equals("country"))throw new IllegalArgumentException("Unknown place field.");
        db.runInTransaction(()->{
            execute("INSERT OR IGNORE INTO place_details(placeId) VALUES(?)",id);
            execute("UPDATE place_details SET "+field+"=? WHERE placeId=?",text.trim(),id);
            if(field.equals("label"))execute("UPDATE still_locations SET placeId=placeId WHERE placeId=?",id);
        });
    }
}
