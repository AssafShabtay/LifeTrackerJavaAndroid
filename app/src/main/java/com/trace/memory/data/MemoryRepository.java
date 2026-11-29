package com.trace.memory.data;

import com.trace.data.db.ActivityDatabase;
import com.trace.memory.engine.JournalDates;
import java.util.List;

public class MemoryRepository extends JournalQueries {
    public MemoryRepository(ActivityDatabase db) { super(db); }

    public Experience require(long id) {
        Experience e = db.journalDao().experience(id);
        if (e == null) throw new IllegalArgumentException("This experience is no longer available.");
        return e;
    }
    public static String title(String value) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("Enter a title to save.");
        return value.trim();
    }
    public static void range(long start,long end) {
        if (end < start) throw new IllegalArgumentException("The end must come after the start.");
    }
    public long save(long id,String title,String body,String category,long start,long end) {
        range(start,end);
        return db.runInTransaction(() -> {
            long now=System.currentTimeMillis();
            Experience e = id == 0 ? new Experience() : require(id);
            if (id == 0) { e.created=now; e.source="manual"; }
            e.title=title(title); e.description=body; e.category=category; e.startTime=start; e.endTime=end;
            e.updated=now; e.customized=true; e.confirmed=true;
            if (id != 0) { db.journalDao().update(e); return id; }
            return db.journalDao().insert(e);
        });
    }
    public void lock(long id) {
        execute("UPDATE experiences SET customized=1,confirmed=1,updated=? WHERE id=?",System.currentTimeMillis(),id);
    }
    public long suggest(long at, Double lat, Double lng) {
        String candidates = "SELECT id FROM experiences WHERE hidden=0 AND startTime<=? AND endTime>=?";
        if (lat == null || lng == null) {
            List<Long> matches = rows(candidates + " LIMIT 2", c -> c.getLong(0), at, at);
            return matches.size() == 1 ? matches.get(0) : 0;
        }
        List<Long> matches = rows(candidates, c -> c.getLong(0), at, at);
        long from = at - 15 * 60_000L, until = at + 15 * 60_000L;
        String locations = "SELECT s.lat,s.lng FROM experience_visits v JOIN still_locations s ON s.id=v.visitId " +
                "WHERE v.experienceId=? AND s.lat IS NOT NULL AND s.lng IS NOT NULL AND (s.startTimeDate IS NULL OR s.startTimeDate<=?) AND (s.endTimeDate IS NULL OR s.endTimeDate>=?) " +
                "UNION ALL SELECT p.lat,p.lng FROM experience_places v JOIN places p ON p.id=v.placeId WHERE v.experienceId=? " +
                "UNION ALL SELECT r.lat,r.lng FROM experience_movements v JOIN route_points r ON r.movementActivityId=v.movementId WHERE v.experienceId=? AND r.timestamp BETWEEN ? AND ? " +
                "UNION ALL SELECT m.startLat,m.startLng FROM experience_movements v JOIN movement_activities m ON m.id=v.movementId WHERE v.experienceId=? AND m.startTimeDate BETWEEN ? AND ? AND m.startLat IS NOT NULL AND m.startLng IS NOT NULL " +
                "UNION ALL SELECT m.endLat,m.endLng FROM experience_movements v JOIN movement_activities m ON m.id=v.movementId WHERE v.experienceId=? AND m.endTimeDate BETWEEN ? AND ? AND m.endLat IS NOT NULL AND m.endLng IS NOT NULL";
        long candidate = 0;
        for (long id : matches) {
            List<double[]> points = rows(locations, c -> new double[]{c.getDouble(0),c.getDouble(1)},
                    id,until,from,id,id,from,until,id,from,until,id,from,until);
            if (points.isEmpty() && matches.size() == 1) return id;
            for (double[] point : points) {
                if (com.trace.memory.engine.EpisodeGrouper.meters(lat,lng,point[0],point[1]) <= 400) {
                    if (candidate != 0) return 0;
                    candidate = id;
                    break;
                }
            }
        }
        return candidate;
    }

    public long addItem(long experience,String kind,String body,String uri,long time,boolean automatic) {
        return db.runInTransaction(() -> {
            require(experience);
            if(uri!=null) {
                if(automatic && number("SELECT count(*) FROM media_exclusions WHERE uri=?",uri)>0) return 0L;
                MemoryItem existing=db.journalDao().item(uri);
                if(existing!=null) {
                    if(!automatic) {
                        execute("UPDATE experiences SET coverUri=NULL WHERE coverUri=? AND id<>?",uri,experience);
                        execute("UPDATE memory_items SET experienceId=?,automatic=0 WHERE id=?",experience,existing.id);
                        lock(experience);
                    }
                    return existing.id;
                }
                if(!automatic) execute("DELETE FROM media_exclusions WHERE uri=?",uri);
            }
            MemoryItem m=new MemoryItem(); m.experienceId=experience; m.kind=kind; m.body=body; m.uri=uri; m.capturedAt=time; m.automatic=automatic;
            if(!automatic) lock(experience);
            return db.journalDao().insert(m);
        });
    }
    public void removeItem(long id) {
        db.runInTransaction(() -> {
            MemoryItem m=db.journalDao().item(id);
            if(m==null) return;
            if(m.uri!=null) {
                execute("INSERT OR IGNORE INTO media_exclusions(uri) VALUES(?)",m.uri);
                execute("UPDATE experiences SET coverUri=NULL WHERE id=? AND coverUri=?",m.experienceId,m.uri);
            }
            execute("DELETE FROM memory_items WHERE id=?",id);
            lock(m.experienceId);
        });
    }
    public void cover(long id,long item) {
        db.runInTransaction(() -> {
            require(id);
            MemoryItem m=db.journalDao().item(item);
            if(m==null || m.experienceId!=id || !"image".equals(m.kind)) throw new IllegalArgumentException("Choose a photo from this experience.");
            execute("UPDATE experiences SET coverUri=? WHERE id=?",m.uri,id); lock(id);
        });
    }
    public void delete(long id) {
        db.runInTransaction(() -> {
            require(id);
            for(MemoryItem m:db.journalDao().items(id)) removeItem(m.id);
            execute("DELETE FROM group_entries WHERE experienceId=?",id);
            execute("DELETE FROM experience_places WHERE experienceId=?",id);
            // Keep the suppressed raw links so a later backfill respects deletion.
            execute("UPDATE experiences SET hidden=1,customized=1,title='',description=NULL,coverUri=NULL,tripId=NULL WHERE id=?",id);
        });
    }
    public void setPlace(long id,long place,boolean added) {
        db.runInTransaction(() -> {
            require(id);
            if(added) execute("INSERT OR IGNORE INTO experience_places VALUES(?,?)",id,place);
            else {
                execute("DELETE FROM experience_places WHERE experienceId=? AND placeId=?",id,place);
                // Detached raw links remain on a hidden suppression record.
                Experience suppress=new Experience(); suppress.hidden=true; suppress.customized=true; suppress.source="suppression";
                if(number("SELECT count(*) FROM experience_visits v JOIN still_locations s ON s.id=v.visitId WHERE v.experienceId=? AND s.placeId=?",id,place)>0) {
                    long tomb=db.journalDao().insert(suppress);
                    execute("UPDATE experience_visits SET experienceId=? WHERE experienceId=? AND visitId IN (SELECT id FROM still_locations WHERE placeId=?)",tomb,id,place);
                }
            }
            lock(id);
        });
    }
    public void merge(long keep,long other) {
        if(keep==other) throw new IllegalArgumentException("Choose another experience.");
        db.runInTransaction(() -> {
            Experience a=require(keep), b=require(other);
            a.startTime=Math.min(a.startTime,b.startTime); a.endTime=Math.max(a.endTime,b.endTime);
            a.description=join(a.description,b.description); if(a.coverUri==null) a.coverUri=b.coverUri;
            if(a.tripId==null) a.tripId=b.tripId; a.updated=System.currentTimeMillis(); a.customized=true; a.confirmed=true;
            db.journalDao().update(a);
            for(String table:new String[]{"experience_visits","experience_movements","memory_items"}) execute("UPDATE "+table+" SET experienceId=? WHERE experienceId=?",keep,other);
            execute("INSERT OR IGNORE INTO group_entries SELECT groupId,? FROM group_entries WHERE experienceId=?",keep,other);
            execute("INSERT OR IGNORE INTO experience_places SELECT ?,placeId FROM experience_places WHERE experienceId=?",keep,other);
            execute("DELETE FROM experiences WHERE id=?",other);
        });
    }
    public long split(long id,long at,String title) {
        return db.runInTransaction(() -> {
            Experience a=require(id);
            if(at<=a.startTime||at>=a.endTime) throw new IllegalArgumentException("Choose a time inside the experience.");
            long second=save(0,title,null,a.category,at,a.endTime);
            execute("UPDATE experiences SET tripId=?,tripLocked=? WHERE id=?",a.tripId,a.tripLocked?1:0,second);
            execute("UPDATE experiences SET endTime=? WHERE id=?",at-1,id);
            lock(id);
            execute("UPDATE experience_visits SET experienceId=? WHERE experienceId=? AND visitId IN (SELECT id FROM still_locations WHERE startTimeDate>=?)",second,id,at);
            execute("UPDATE experience_movements SET experienceId=? WHERE experienceId=? AND movementId IN (SELECT id FROM movement_activities WHERE startTimeDate>=?)",second,id,at);
            execute("UPDATE memory_items SET experienceId=? WHERE experienceId=? AND capturedAt>=?",second,id,at);
            execute("INSERT OR IGNORE INTO group_entries SELECT groupId,? FROM group_entries WHERE experienceId=?",second,id);
            execute("INSERT OR IGNORE INTO experience_places SELECT ?,placeId FROM experience_places WHERE experienceId=?",second,id);
            if(a.coverUri!=null && number("SELECT count(*) FROM memory_items WHERE experienceId=? AND uri=?",second,a.coverUri)>0) {
                execute("UPDATE experiences SET coverUri=NULL WHERE id=?",id);
                execute("UPDATE experiences SET coverUri=? WHERE id=?",a.coverUri,second);
            }
            return second;
        });
    }
    public static String join(String a,String b) {
        if(a==null||a.trim().isEmpty()) return b;
        return b==null||b.trim().isEmpty()?a:a+"\n\n"+b;
    }
}
