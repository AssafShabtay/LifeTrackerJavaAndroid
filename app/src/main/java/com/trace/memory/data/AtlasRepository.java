package com.trace.memory.data;

import com.trace.data.db.ActivityDatabase;
import java.util.ArrayList;
import java.util.List;

public final class AtlasRepository extends JournalQueries {
    public static final class Point {
        public final double lat,lng;
        public final long place,experience,route;
        public final String name;
        public Point(double lat,double lng,long place,long experience,long route,String name){
            this.lat=lat;this.lng=lng;this.place=place;this.experience=experience;this.route=route;this.name=name;
        }
    }
    public AtlasRepository(ActivityDatabase db){super(db);}
    public List<Point> points(long experience,long trip,long from,long until) {
        List<Object> values=new ArrayList<>();
        String where=" WHERE e.hidden=0 AND e.startTime<? AND e.endTime>=?";values.add(until);values.add(from);
        if(experience!=0){where+=" AND e.id=?";values.add(experience);}
        if(trip!=0){where+=" AND e.tripId=?";values.add(trip);}
        Object[] args=values.toArray();
        String select="SELECT p.lat,p.lng,p.id,min(e.id),"+PLACE_LABEL+" FROM "+LOCATIONS+" l JOIN places p ON p.id=l.placeId JOIN experiences e ON e.id=l.experienceId";
        List<Point> points=rows(select+where+" GROUP BY p.id ORDER BY max(e.startTime) DESC LIMIT 1000",c->new Point(c.getDouble(0),c.getDouble(1),c.getLong(2),c.getLong(3),0,c.getString(4)),args);
        points.addAll(rows("SELECT s.lat,s.lng,e.id,e.title FROM experience_visits l JOIN still_locations s ON l.visitId=s.id JOIN experiences e ON e.id=l.experienceId"+where+
                " AND s.placeId IS NULL AND s.lat IS NOT NULL AND s.lng IS NOT NULL ORDER BY e.startTime DESC LIMIT 500",
                c->new Point(c.getDouble(0),c.getDouble(1),0,c.getLong(2),0,c.getString(3)),args));
        String movements=" FROM experience_movements v JOIN experiences e ON e.id=v.experienceId JOIN movement_activities m ON m.id=v.movementId";
        String routes=movements+" JOIN route_points r ON r.movementActivityId=m.id"+where+" AND r.timestamp>=? AND r.timestamp<?";
        values.add(from);values.add(until);Object[] routeArgs=values.toArray();
        long stride=Math.max(1,(number("SELECT count(*)"+routes,routeArgs)+1199)/1200);
        points.addAll(rows("SELECT r.lat,r.lng,e.id,m.id,e.title"+routes+" AND r.id%"+stride+"=0 ORDER BY m.id,r.timestamp LIMIT 1600",
                c->new Point(c.getDouble(0),c.getDouble(1),0,c.getLong(2),c.getLong(3),c.getString(4)),routeArgs));
        if(points.isEmpty()) points.addAll(rows("SELECT m.startLat,m.startLng,e.id,e.title"+movements+where+" AND m.startLat IS NOT NULL AND m.startLng IS NOT NULL LIMIT 500",
                c->new Point(c.getDouble(0),c.getDouble(1),0,c.getLong(2),0,c.getString(3)),args));
        return points;
    }
}
