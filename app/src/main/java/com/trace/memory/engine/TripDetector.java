package com.trace.memory.engine;

import android.content.Context;
import com.trace.data.db.ActivityDatabase;
import com.trace.data.model.Place;
import com.trace.memory.data.*;
import java.util.ArrayList;
import java.util.List;

/** A trip candidate requires geographic evidence and an overnight away from a known home. */
public final class TripDetector {
    public static final long HOUR=3600000L;
    public static final class Stay {
        public long id,start,end;
        public double distance;
        public String name;
    }
    public static final class Candidate {
        public long first,start,end;
        public String destination;
    }
    public static List<Candidate> detect(List<Stay> stays,double awayMeters,long minimumAway) {
        List<Candidate> out=new ArrayList<>();
        Candidate current=null;
        for(Stay s:stays) {
            if(s.distance<awayMeters) {current=null;continue;}
            if(current==null || s.start-current.end>36*HOUR) {
                current=new Candidate();current.first=s.id;current.start=s.start;current.end=s.end;
                current.destination=s.name;out.add(current);
            } else {
                current.end=Math.max(current.end,s.end);
                if(current.destination==null)current.destination=s.name;
            }
        }
        out.removeIf(c->c.end-c.start<minimumAway || JournalDates.day(c.start)==JournalDates.day(c.end));
        return out;
    }
    public static void refresh(Context context,ActivityDatabase db,long day) {
        long homeId=MediaLibrary.settings(context).getLong("home",0);
        Place home=homeId==0?db.placeDao().getHomePlace():db.placeDao().getPlaceById(homeId);
        TravelRepository trips=new TravelRepository(db);
        long from=day-2*CaptureQueue.DAY,until=day+3*CaptureQueue.DAY;
        db.runInTransaction(()->{
            if(home!=null) {
                List<Stay> stays=trips.rows("SELECT s.id,s.startTimeDate,s.endTimeDate,s.lat,s.lng,"+
                        "CASE WHEN p.geofencePlaceId IS NULL AND s.geofencePlaceId IS NULL THEN coalesce(p.name,s.placeName) END FROM still_locations s LEFT JOIN places p ON s.placeId=p.id "+
                        "WHERE s.startTimeDate<? AND s.endTimeDate>=? AND s.lat IS NOT NULL AND s.lng IS NOT NULL ORDER BY s.startTimeDate",c->{
                    Stay s=new Stay();s.id=c.getLong(0);s.start=c.getLong(1);s.end=c.getLong(2);
                    s.distance=EpisodeGrouper.meters(home.getLat(),home.getLng(),c.getDouble(3),c.getDouble(4));s.name=c.getString(5);return s;
                },until,from);
                for(Candidate c:detect(stays,80000,12*HOUR)) trips.suggest(c);
            }
            trips.assign(from,until);
        });
    }
}
