package com.trace.ui.journal;

import com.trace.memory.data.*;
import com.trace.memory.engine.JournalDates;
import java.util.*;

final class TravelPages {
    static void list(JournalPages p){
        TravelRepository repo=new TravelRepository(p.db);
        p.rows.add(JournalRow.heading("Trips","Travel journals.",null));
        p.rows.add(JournalRow.action("＋  Create a trip","newTrip"));
        List<TravelJournal> list=repo.list(p.args.getInt("offset"));
        if(list.isEmpty())p.rows.add(JournalRow.empty("Your travels belong here.","Create a journal for a past trip or one still to come. Trace can suggest overnight trips when you set a familiar home place in You."));
        String[] sections={"Ongoing","Suggestions","Upcoming","Completed"};
        for(String section:sections) {
            boolean began=false;
            for(int i=0;i<Math.min(list.size(),JournalQueries.PAGE_SIZE);i++) {
                TravelJournal t=list.get(i);String group=t.status.equals("suggested")?"Suggestions":t.startTime>p.now?"Upcoming":t.endTime<p.now?"Completed":"Ongoing";
                if(!group.equals(section))continue;
                if(!began)p.rows.add(JournalRow.section(section));began=true;
                String body=JournalDates.date(t.startTime)+" – "+JournalDates.date(t.endTime);
                if(t.destination!=null&&!t.destination.isEmpty()) body+="\n"+t.destination;
                int n=repo.count(t);body+=" · "+n+(n==1?" experience":" experiences");
                p.rows.add(new JournalRow(JournalRow.Type.CARD,t.title,body,t.status.equals("suggested")?"Suggested trip":null,"trip",t.id,repo.cover(t)));
            }
        }
        if(p.args.getInt("offset")>0)p.rows.add(JournalRow.link("Previous page",null,"pageBack",0));
        if(list.size()>JournalQueries.PAGE_SIZE)p.rows.add(JournalRow.link("Next page",null,"pageNext",0));
    }
    static void detail(JournalPages p){
        TravelRepository repo=new TravelRepository(p.db);long id=p.args.getLong("id");
        TravelJournal t=repo.requireTrip(id);boolean suggested=t.status.equals("suggested");
        String cover=repo.cover(t);if(cover!=null)p.rows.add(JournalRow.cover(cover));
        p.rows.add(JournalRow.heading(suggested?"Suggested trip":"Travel journal",t.title,JournalDates.date(t.startTime)+" – "+JournalDates.date(t.endTime)));
        if(t.destination!=null&&!t.destination.isEmpty())p.rows.add(JournalRow.text(t.destination,t.notes));
        else if(t.notes!=null&&!t.notes.isEmpty())p.rows.add(JournalRow.text(null,t.notes));
        if(suggested){
            p.rows.add(JournalRow.text("Time away","Overnight visits were recorded away from your familiar home place."));
            p.rows.add(JournalRow.action("Confirm trip","confirmTrip"));
            p.rows.add(JournalRow.link("Dismiss suggestion",null,"rejectTrip",id));
        }
        JournalQueries.Filter filter=new JournalQueries.Filter();filter.offset=p.args.getInt("offset");filter.oldestFirst=true;
        if(suggested){filter.from=t.startTime;filter.until=t.endTime+1;}else filter.trip=id;
        List<AtlasRepository.Point> points=new AtlasRepository(p.db).points(0,suggested?0:id,suggested?t.startTime:Long.MIN_VALUE,suggested?t.endTime+1:Long.MAX_VALUE);
        if(!points.isEmpty()){p.rows.add(JournalRow.section("Travel map"));p.rows.add(JournalRow.map(points));}
        int count=repo.count(t);
        if(count>0){
            p.rows.add(JournalRow.section("Trip recap"));
            p.rows.add(JournalRow.text(null,repo.recap(suggested?t.startTime:Long.MIN_VALUE,suggested?t.endTime+1:Long.MAX_VALUE,suggested?0:id)));
            p.rows.add(JournalRow.section("Days on the road"));p.cards(filter,true);
        }else p.rows.add(JournalRow.text("An open itinerary","Add experiences to this trip as your journey unfolds."));
        if(!suggested) {
            List<JournalQueries.Choice> items=repo.choices("SELECT m.id,CASE m.kind WHEN 'image' THEN 'Photograph' ELSE 'Video' END FROM memory_items m JOIN experiences e ON e.id=m.experienceId WHERE e.tripId=? AND e.hidden=0 AND m.kind IN ('image','video') ORDER BY m.capturedAt LIMIT 12",id);
            if(!items.isEmpty())p.rows.add(JournalRow.section("From the camera roll"));
            for(JournalQueries.Choice c:items)p.rows.add(JournalRow.link(c.title,null,"item",c.id));
        }
        p.rows.add(JournalRow.section("Travel journal settings"));
        p.rows.add(JournalRow.link("Edit travel journal","Title, dates, destinations and notes","editTrip",id));
        p.rows.add(JournalRow.link("Choose cover photograph",null,"tripCover",id));
        if(!suggested)p.rows.add(JournalRow.link("Add an experience",null,"tripAdd",id));
        p.rows.add(JournalRow.link("Merge travel journals",null,"tripMerge",id));
        if(t.endTime>t.startTime+60000)p.rows.add(JournalRow.link("Split this trip",null,"tripSplit",id));
    }
}
