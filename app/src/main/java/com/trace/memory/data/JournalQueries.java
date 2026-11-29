package com.trace.memory.data;

import com.trace.data.db.ActivityDatabase;
import java.util.ArrayList;
import java.util.List;

public class JournalQueries extends JournalSql {
    public static final int PAGE_SIZE = 30;
    public static final String LOCATIONS = "(SELECT v.experienceId,s.placeId FROM experience_visits v JOIN still_locations s ON v.visitId=s.id WHERE s.placeId IS NOT NULL UNION SELECT experienceId,placeId FROM experience_places)";
    public static final String PLACE_LABEL = "coalesce((SELECT nullif(label,'') FROM place_details WHERE placeId=p.id),CASE WHEN p.geofencePlaceId IS NULL AND length(trim(p.name))>0 THEN p.name ELSE printf('%.3f°, %.3f°',p.lat,p.lng) END)";
    public JournalQueries(ActivityDatabase db) { super(db); }

    public static final class Filter {
        public long from = Long.MIN_VALUE, until = Long.MAX_VALUE;
        public long trip, group, place;
        public int offset;
        public Long afterStart;
        public long afterId;
        public String category, text;
        public boolean withMedia, oldestFirst, anniversary;
    }

    public static final class Card {
        public long id, start, end;
        public String title, category, cover, body, place;
        public int media;
    }
    public static final class Choice {
        public final long id;
        public final String title;
        public Choice(long id, String title) { this.id = id; this.title = title; }
        @Override public String toString() { return title; }
    }

    public List<Card> cards(Filter f) {
        ArrayList<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT e.id,e.title,e.category,e.startTime,e.endTime," +
                "coalesce(e.coverUri,(SELECT uri FROM memory_items WHERE experienceId=e.id AND kind='image' ORDER BY capturedAt LIMIT 1))," +
                "(SELECT count(*) FROM memory_items WHERE experienceId=e.id AND kind IN ('image','video'))," +
                "coalesce(nullif(e.description,''),(SELECT body FROM memory_items WHERE experienceId=e.id AND kind='note' ORDER BY capturedAt LIMIT 1))," +
                "(SELECT " + PLACE_LABEL + " FROM " + LOCATIONS + " l JOIN places p ON p.id=l.placeId WHERE l.experienceId=e.id LIMIT 1) " +
                "FROM experiences e WHERE e.hidden=0 AND e.startTime<? AND e.endTime>=?");
        args.add(f.until); args.add(f.from);
        if (f.trip != 0) add(sql,args," AND e.tripId=?",f.trip);
        if (f.category != null) add(sql,args," AND e.category=?",f.category);
        if (f.place != 0) add(sql,args," AND EXISTS(SELECT 1 FROM " + LOCATIONS + " l WHERE l.experienceId=e.id AND l.placeId=?)",f.place);
        if (f.group != 0) add(sql,args," AND EXISTS(SELECT 1 FROM memory_groups g WHERE g.id=? AND ((g.kind='Chapter' AND e.startTime<=g.endTime AND e.endTime>=g.startTime) OR EXISTS(SELECT 1 FROM group_entries x WHERE x.groupId=g.id AND x.experienceId=e.id)))",f.group);
        if (f.withMedia) sql.append(" AND EXISTS(SELECT 1 FROM memory_items m WHERE m.experienceId=e.id AND m.kind IN ('image','video'))");
        if (f.anniversary) add(sql,args," AND strftime('%d',e.startTime/1000,'unixepoch','localtime')=strftime('%d',?/1000,'unixepoch','localtime')",f.until);
        if (f.text != null && !f.text.trim().isEmpty()) {
            String needle = f.text.trim().toLowerCase(java.util.Locale.ROOT);
            String match = "instr(lower(coalesce(%s,'')),?)>0";
            sql.append(" AND (");
            String[] fields = {"e.title","e.description","e.category","date(e.startTime/1000,'unixepoch','localtime')",
                    "(SELECT title||' '||coalesce(destination,'') FROM trips WHERE id=e.tripId)"};
            for (String field : fields) { sql.append(String.format(java.util.Locale.ROOT,match,field)).append(" OR "); args.add(needle); }
            String[] related = {
                    "SELECT 1 FROM memory_items WHERE experienceId=e.id AND " + String.format(match,"body"),
                    "SELECT 1 FROM " + LOCATIONS + " l JOIN places p ON p.id=l.placeId WHERE l.experienceId=e.id AND " + String.format(match,PLACE_LABEL+"||' '||coalesce((SELECT coalesce(city,'')||' '||coalesce(country,'') FROM place_details WHERE placeId=p.id),'')"),
                    "SELECT 1 FROM experience_movements l JOIN movement_activities m ON m.id=l.movementId WHERE l.experienceId=e.id AND " + String.format(match,"m.activityTypeName"),
                    "SELECT 1 FROM memory_groups g WHERE (EXISTS(SELECT 1 FROM group_entries x WHERE x.groupId=g.id AND x.experienceId=e.id) OR (g.kind='Chapter' AND e.startTime<=g.endTime AND e.endTime>=g.startTime)) AND " + String.format(match,"g.title")};
            for (int i=0; i<related.length; i++) {
                if (i>0) sql.append(" OR ");
                sql.append("EXISTS(").append(related[i]).append(")"); args.add(needle);
            }
            sql.append(")");
        }
        if (f.afterStart != null) {
            String direction = f.oldestFirst ? ">" : "<";
            // startTime's SQLite index also orders equal timestamps by the integer primary key.
            sql.append(" AND e.startTime").append(direction).append("=? AND (e.startTime<>? OR e.id").append(direction).append("?)");
            args.add(f.afterStart);
            args.add(f.afterStart);
            args.add(f.afterId);
        }
        sql.append(f.oldestFirst ? " ORDER BY e.startTime,e.id" : " ORDER BY e.startTime DESC,e.id DESC");
        sql.append(" LIMIT ? OFFSET ?"); args.add(PAGE_SIZE + 1); args.add(f.afterStart == null ? f.offset : 0);
        return rows(sql.toString(), c -> {
            Card item = new Card();
            item.id=c.getLong(0); item.title=c.getString(1); item.category=c.getString(2);
            item.start=c.getLong(3); item.end=c.getLong(4); item.cover=c.getString(5);
            item.media=c.getInt(6); item.body=c.getString(7); item.place=c.getString(8);
            return item;
        }, args.toArray());
    }

    private static void add(StringBuilder sql, List<Object> args, String condition, Object arg) { sql.append(condition); args.add(arg); }
    public List<Choice> choices(String sql, Object... args) { return rows(sql, c -> new Choice(c.getLong(0),c.getString(1)), args); }
    public List<Choice> places(long experience) {
        String condition = experience == 0 ? "" : " WHERE p.id IN (SELECT placeId FROM " + LOCATIONS + " WHERE experienceId=?)";
        return choices("SELECT p.id," + PLACE_LABEL + " label FROM places p" + condition + " ORDER BY label", experience == 0 ? new Object[0] : new Object[]{experience});
    }
    public List<Choice> tripChoices() { return choices("SELECT id,title FROM trips WHERE status='confirmed' ORDER BY startTime DESC"); }
    public List<Choice> groupChoices() { return choices("SELECT id,title FROM memory_groups ORDER BY title"); }
    public List<Choice> memberships(long id) {
        return choices("SELECT g.id,g.title FROM memory_groups g JOIN experiences e ON e.id=? WHERE (g.kind='Chapter' AND g.startTime<=e.endTime AND g.endTime>=e.startTime) OR EXISTS(SELECT 1 FROM group_entries x WHERE x.groupId=g.id AND x.experienceId=e.id) ORDER BY g.title",id);
    }
    public List<Choice> near(long start,long omit) {
        return choices("SELECT id,title FROM experiences WHERE hidden=0 AND id<>? ORDER BY abs(startTime-?) LIMIT 40",omit,start);
    }
    public String movements(long id) {
        return string("SELECT group_concat(DISTINCT m.activityTypeName) FROM experience_movements l JOIN movement_activities m ON m.id=l.movementId WHERE l.experienceId=?",id);
    }
    public String recap(long from, long until, long trip) {
        String condition="e.hidden=0 AND e.startTime<? AND e.endTime>=?" + (trip==0?"":" AND e.tripId=?");
        Object[] args=trip==0?new Object[]{until,from}:new Object[]{until,from,trip};
        long count=number("SELECT count(*) FROM experiences e WHERE "+condition,args);
        if(count==0) return null;
        List<String> titles=rows("SELECT e.title FROM experiences e WHERE "+condition+" ORDER BY e.startTime,e.id LIMIT 3",c->c.getString(0),args);
        long photos=number("SELECT count(*) FROM memory_items m JOIN experiences e ON e.id=m.experienceId WHERE m.kind IN ('image','video') AND "+condition,args);
        String opening=count==1?"One experience":count+" experiences";
        return opening + " in your journal. " + android.text.TextUtils.join(" · ", titles) + (photos==0?"":"\n"+photos+(photos==1?" photo or video saved.":" photos and videos saved."));
    }
    public long rawCount(long from,long until) {
        return number("SELECT (SELECT count(*) FROM still_locations WHERE startTimeDate<? AND coalesce(endTimeDate,startTimeDate)>=?)+(SELECT count(*) FROM movement_activities WHERE startTimeDate<? AND coalesce(endTimeDate,startTimeDate)>=?)+(SELECT count(*) FROM sleep_session WHERE startTime<? AND coalesce(endTime,startTime)>=?)",until,from,until,from,until,from);
    }
}
