package com.trace.memory.engine;

import android.database.Cursor;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.Experience;
import com.trace.memory.data.JournalSql;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Reconciles source references transactionally. User-owned entries and saved media survive backfill. */
public final class ExperienceEngine extends JournalSql {
    private final EpisodeGrouper.Rules rules;
    private final Set<Long> activeVisits, activeMovements;

    public ExperienceEngine(ActivityDatabase db, EpisodeGrouper.Rules rules) {
        this(db,rules,java.util.Collections.emptySet(),java.util.Collections.emptySet());
    }
    public ExperienceEngine(ActivityDatabase db, EpisodeGrouper.Rules rules, Set<Long> visits, Set<Long> movements) {
        super(db);
        this.rules = rules;
        activeVisits = visits;
        activeMovements = movements;
    }

    public Long processNext(long now) {
        return db.runInTransaction(() -> {
            Long bucket=db.journalDao().nextBucket();
            if(bucket==null) return null;
            long first=JournalDates.day(bucket*CaptureQueue.DAY);
            long end=(bucket+1)*CaptureQueue.DAY;
            for(long start=first;start<end;start=JournalDates.next(start)) reconcile(start,JournalDates.next(start),now);
            db.journalDao().finish(bucket);
            return bucket;
        });
    }

    private void reconcile(long from,long to,long now) {
        List<Long> previous=rows("SELECT id FROM experiences WHERE startTime>=? AND startTime<? AND source='capture' AND customized=0 AND hidden=0",c->c.getLong(0),from,to);
        List<EpisodeGrouper.Observation> observations=observations("still_locations","experience_visits","visitId",
                "s.placeId,coalesce((SELECT nullif(label,'') FROM place_details WHERE placeId=s.placeId),CASE WHEN p.geofencePlaceId IS NULL AND s.geofencePlaceId IS NULL THEN coalesce(p.name,s.placeName) END),s.lat,s.lng,NULL,NULL",false,from,to,now);
        observations.addAll(observations("movement_activities","experience_movements","movementId",
                "NULL,s.activityTypeName,s.startLat,s.startLng,s.endLat,s.endLng",true,from,to,now));
        Set<Long> used=new HashSet<>();
        for(EpisodeGrouper.Episode group:EpisodeGrouper.group(observations,rules)) {
            Experience entry=null;
            for(EpisodeGrouper.Observation o:group.records) {
                if(o.owner>0&&!used.contains(o.owner)) {entry=db.journalDao().stored(o.owner);break;}
            }
            boolean fresh=entry==null;
            if(fresh) {entry=new Experience();entry.source="capture";entry.created=now;}
            if(fresh || entry.hidden || entry.startTime!=group.start || entry.endTime!=group.end ||
                    !Objects.equals(entry.title,group.title) || !Objects.equals(entry.category,group.category)) {
                entry.startTime=group.start;entry.endTime=group.end;entry.title=group.title;entry.category=group.category;
                entry.updated=now;entry.hidden=false;
                if(fresh) entry.id=db.journalDao().insert(entry); else db.journalDao().update(entry);
            }
            used.add(entry.id);
            for(EpisodeGrouper.Observation o:group.records) {
                if(o.owner==entry.id) continue;
                String table=o.moving?"experience_movements(movementId":"experience_visits(visitId";
                execute("INSERT OR REPLACE INTO "+table+",experienceId) VALUES(?,?)",o.id,entry.id);
            }
        }
        // A generated shell can disappear from the feed only while it contains no saved material.
        // Retain the database row and all references so a corrected observation can bring it back.
        for(long id:previous) if(!used.contains(id)) execute("UPDATE experiences SET hidden=1 WHERE id=? AND customized=0 AND confirmed=0 AND tripId IS NULL AND coverUri IS NULL AND description IS NULL " +
                "AND NOT EXISTS(SELECT 1 FROM memory_items WHERE experienceId=experiences.id) AND NOT EXISTS(SELECT 1 FROM group_entries WHERE experienceId=experiences.id) " +
                "AND NOT EXISTS(SELECT 1 FROM experience_places WHERE experienceId=experiences.id)",id);
    }

    private List<EpisodeGrouper.Observation> observations(String table,String link,String key,String fields,boolean moving,long from,long to,long now) {
        String evidence = moving ? "CASE WHEN s.endTimeDate IS NULL THEN (SELECT max(timestamp) FROM route_points WHERE movementActivityId=s.id) END" : "NULL";
        String sql="SELECT s.id,s.startTimeDate,s.endTimeDate,e.id,"+fields+","+evidence+" FROM "+table+" s LEFT JOIN "+link+
                " l ON l."+key+"=s.id LEFT JOIN experiences e ON e.id=l.experienceId "+
                (moving?"":"LEFT JOIN places p ON p.id=s.placeId ")+
                "WHERE s.startTimeDate>=? AND s.startTimeDate<? AND (e.id IS NULL OR (e.customized=0 AND e.source='capture'))";
        return rows(sql,c->{
            EpisodeGrouper.Observation o=new EpisodeGrouper.Observation();
            o.id=c.getLong(0);o.start=c.getLong(1);
            o.end = c.isNull(2) ? Math.max(o.start,c.getLong(10)) : c.getLong(2);
            if (c.isNull(2) && (moving ? activeMovements : activeVisits).contains(o.id)) o.end = Math.max(o.end,now);
            o.owner=c.getLong(3);o.place=c.getLong(4);o.moving=moving;
            if(moving) o.activity=c.getString(5); else o.name=c.getString(5);
            o.lat=coordinate(c,6);o.lng=coordinate(c,7);o.endLat=coordinate(c,8);o.endLng=coordinate(c,9);
            return o;
        },from,to);
    }
    private static Double coordinate(Cursor c,int column) {return c.isNull(column)?null:c.getDouble(column);}
}
