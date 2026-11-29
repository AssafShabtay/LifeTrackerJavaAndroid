package com.trace.memory.data;

import com.trace.data.db.ActivityDatabase;

public final class ArchiveStatistics extends JournalQueries {
    public final long first,experiences,days,places,cities,countries,trips;
    public ArchiveStatistics(ActivityDatabase db){
        super(db);
        first=number("SELECT min(stamp) FROM (SELECT min(startTime) stamp FROM experiences WHERE hidden=0 UNION ALL SELECT min(startTimeDate) FROM still_locations UNION ALL SELECT min(startTimeDate) FROM movement_activities UNION ALL SELECT min(startTime) FROM sleep_session)");
        experiences=number("SELECT count(*) FROM experiences WHERE hidden=0");
        String dates="SELECT date(startTime/1000,'unixepoch','localtime') first,date(endTime/1000,'unixepoch','localtime') last FROM experiences WHERE hidden=0 "+
                "UNION ALL SELECT date(startTimeDate/1000,'unixepoch','localtime'),date(coalesce(endTimeDate,startTimeDate)/1000,'unixepoch','localtime') FROM still_locations WHERE startTimeDate IS NOT NULL "+
                "UNION ALL SELECT date(startTimeDate/1000,'unixepoch','localtime'),date(coalesce(endTimeDate,startTimeDate)/1000,'unixepoch','localtime') FROM movement_activities WHERE startTimeDate IS NOT NULL "+
                "UNION ALL SELECT date(startTime/1000,'unixepoch','localtime'),date(coalesce(endTime,startTime)/1000,'unixepoch','localtime') FROM sleep_session WHERE startTime IS NOT NULL";
        days=number("WITH RECURSIVE spans(first,last) AS ("+dates+"), days(d,last) AS (SELECT first,last FROM spans UNION SELECT date(d,'+1 day'),last FROM days WHERE d<last) SELECT count(DISTINCT d) FROM days");
        String visited=" FROM (SELECT placeId FROM still_locations WHERE placeId IS NOT NULL UNION SELECT l.placeId FROM experience_places l JOIN experiences e ON e.id=l.experienceId WHERE e.hidden=0) v LEFT JOIN place_details d ON d.placeId=v.placeId";
        places=number("SELECT count(*)"+visited);
        cities=number("SELECT count(DISTINCT lower(trim(city))||'|'||coalesce(lower(trim(country)),''))"+visited+" WHERE length(trim(city))>0");
        countries=number("SELECT count(DISTINCT lower(trim(country)))"+visited+" WHERE length(trim(country))>0");
        trips=number("SELECT count(*) FROM trips WHERE status='confirmed'");
    }
}
