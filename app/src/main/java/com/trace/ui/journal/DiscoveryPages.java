package com.trace.ui.journal;

import com.trace.memory.data.*;
import com.trace.memory.engine.*;
import com.trace.data.model.Place;
import java.util.*;

final class DiscoveryPages {
    private final JournalPages page;
    private final DiscoveryRepository repo;
    DiscoveryPages(JournalPages page){this.page=page;repo=new DiscoveryRepository(page.db);}
    void read(String screen){
        switch(screen){
            case "explore" -> explore();
            case "search" -> search();
            case "world" -> world();
            case "place" -> place();
            case "forgotten" -> forgotten();
            case "anniversary" -> anniversary();
            case "chapters","collections" -> groups(screen.equals("chapters")?"Chapter":"Collection");
            case "group" -> group();
            case "recap" -> recap();
            case "milestones" -> milestones();
        }
    }
    private List<JournalRow> rows(){return page.rows;}
    private void explore(){
        rows().add(JournalRow.heading("Explore","Worth revisiting.",null));
        rows().add(JournalRow.action("Search your memories","searchInput"));
        rows().add(JournalRow.section("Travel"));
        rows().add(JournalRow.link("Trips","Travel journals and suggestions","trips",0));
        rows().add(JournalRow.section("Your world"));
        long since=JournalDates.shift(page.now,Calendar.MONTH,-3);
        List<AtlasRepository.Point> points=new AtlasRepository(page.db).points(0,0,since,page.now+1);
        if(!points.isEmpty())rows().add(JournalRow.map(points));
        rows().add(JournalRow.link("Open your life map","Places and journeys across your journal","world",0));
        rows().add(JournalRow.section("On this day"));
        JournalQueries.Filter f=anniversaryFilter();
        List<JournalQueries.Card> memories=repo.cards(f);
        if(memories.isEmpty())rows().add(JournalRow.text(null,"Memories from this date in earlier months and years will appear here."));
        else {
            JournalQueries.Card c=memories.get(0);
            rows().add(new JournalRow(JournalRow.Type.CARD,c.title,JournalDates.date(c.start),c.category,"experience",c.id,c.cover));
            if(memories.size()>1)rows().add(JournalRow.link("See more from this date",null,"anniversary",0));
        }
        List<JournalQueries.Choice> forgotten=repo.forgotten(JournalDates.shift(page.now,Calendar.MONTH,-3),2,0);
        rows().add(JournalRow.section("Forgotten places"));
        if(forgotten.isEmpty())rows().add(JournalRow.text(null,"Places you last visited more than three months ago will appear here."));
        else {for(JournalQueries.Choice c:forgotten)rows().add(JournalRow.link(c.title,"Revisit this place","place",c.id));rows().add(JournalRow.link("Browse forgotten places",null,"forgotten",0));}
        rows().add(JournalRow.section("Your archive"));
        rows().add(JournalRow.link("Life chapters","The periods that shaped your life","chapters",0));
        rows().add(JournalRow.link("Collections","Memories you keep together","collections",0));
        rows().add(JournalRow.link("Milestones","The moments that mattered","milestones",0));
        rows().add(JournalRow.link("Life recaps","Revisit a day, a month or a year","recap",0));
    }
    private void milestones(){
        rows().add(JournalRow.heading("Your archive","Milestones.",null));
        rows().add(JournalRow.action("Add a milestone","milestone"));
        JournalQueries.Filter f=new JournalQueries.Filter();f.category="Milestone";f.offset=page.args.getInt("offset");
        if(!page.cards(f,true))rows().add(JournalRow.empty("Mark a moment.","Firsts, achievements and turning points you add will appear here."));
    }
    private JournalQueries.Filter anniversaryFilter(){
        JournalQueries.Filter f=new JournalQueries.Filter();f.until=JournalDates.day(page.now);f.anniversary=true;f.offset=page.args.getInt("offset");return f;
    }
    private void anniversary(){
        rows().add(JournalRow.heading("Rediscover","On this day.",JournalDates.heading(page.now)));
        if(!page.cards(anniversaryFilter(),true))rows().add(JournalRow.empty("A date to return to","No earlier experiences match this day of the month."));
    }
    private void search(){
        String query=page.args.getString("query","");rows().add(JournalRow.heading("Memory search","Search the archive.",null));
        rows().add(JournalRow.link(query.isEmpty()?"Enter a search":query,"Place, title, note, date, activity or collection","searchInput",0));
        if(query.isEmpty())return;
        JournalQueries.Filter f=new JournalQueries.Filter();f.offset=page.args.getInt("offset");MemorySearch.apply(f,query,page.now);
        if(!page.cards(f,true))rows().add(JournalRow.empty("No memories found","Try another name, a word from a note, or a date."));
    }
    private void world(){
        long from=page.args.getLong("from",Long.MIN_VALUE),to=page.args.getLong("until",Long.MAX_VALUE);
        rows().add(JournalRow.heading("Your world","A life in places.",null));rows().add(JournalRow.link("Time range",page.args.getString("range","All time"),"worldRange",0));
        List<AtlasRepository.Point> points=new AtlasRepository(page.db).points(0,0,from,to);
        if(points.isEmpty()){rows().add(JournalRow.empty("Your map begins here.","Places and recorded journeys will appear as you capture them."));return;}
        rows().add(JournalRow.map(points));rows().add(JournalRow.section("On this map"));
        int offset=page.args.getInt("offset"),n=0;Set<String> seen=new HashSet<>();
        for(AtlasRepository.Point p:points){
            String key=p.place!=0?"p"+p.place:"e"+p.experience;
            if(!seen.add(key))continue;
            if(n++<offset)continue;
            if(n>offset+JournalQueries.PAGE_SIZE)break;
            rows().add(JournalRow.link(p.name,p.place==0?"Recorded journey":"Visited place",p.place==0?"experience":"place",p.place==0?p.experience:p.place));
        }
        pager(n>offset+JournalQueries.PAGE_SIZE);
    }
    private void place(){
        long id=page.args.getLong("id");Place p=page.db.placeDao().getPlaceById(id);
        if(p==null){rows().add(JournalRow.empty("Place unavailable","Its original location record is no longer in the archive."));return;}
        PlaceDetails info=page.db.journalDao().placeDetails(id);String name=repo.label(id);
        String region=info==null?null:MemoryRepository.join(info.city,info.country);
        rows().add(JournalRow.heading("Visited place",name,region==null?null:region.replace("\n\n"," · ")));
        rows().add(JournalRow.map(Collections.singletonList(new AtlasRepository.Point(p.getLat(),p.getLng(),id,0,0,name))));
        rows().add(JournalRow.link("Edit place details","Name, city and country","placeLabel",id));
        if(p.getGeofencePlaceId()!=null)rows().add(JournalRow.text("Saved business reference",p.getGeofencePlaceId()));
        rows().add(JournalRow.section("Experiences here"));JournalQueries.Filter f=new JournalQueries.Filter();f.place=id;f.offset=page.args.getInt("offset");
        if(!page.cards(f,true))rows().add(JournalRow.text(null,"There are no linked experiences here yet."));
    }
    private void forgotten(){
        rows().add(JournalRow.heading("Rediscover","Forgotten places.","Last visited more than three months ago."));
        List<JournalQueries.Choice> places=repo.forgotten(JournalDates.shift(page.now,Calendar.MONTH,-3),JournalQueries.PAGE_SIZE+1,page.args.getInt("offset"));
        if(places.isEmpty())rows().add(JournalRow.empty("No places to revisit yet","Older visits will appear here as your archive grows."));
        for(int i=0;i<Math.min(places.size(),JournalQueries.PAGE_SIZE);i++)rows().add(JournalRow.link(places.get(i).title,null,"place",places.get(i).id));
        pager(places.size()>JournalQueries.PAGE_SIZE);
    }
    private void groups(String kind){
        boolean chapter=kind.equals("Chapter");rows().add(JournalRow.heading("Your archive",chapter?"Life chapters.":"Collections.",null));
        rows().add(JournalRow.action(chapter?"Create a chapter":"Create a collection",chapter?"newChapter":"newCollection"));
        List<JournalQueries.Choice> groups=repo.groups(kind,page.args.getInt("offset"));
        if(groups.isEmpty())rows().add(JournalRow.empty(chapter?"Begin a chapter.":"Gather a collection.",chapter?"Choose a name and dates. Experiences and travels from that period will appear together.":"Choose memories from any part of your life to keep together."));
        for(int i=0;i<Math.min(groups.size(),JournalQueries.PAGE_SIZE);i++)rows().add(JournalRow.link(groups.get(i).title,kind,"group",groups.get(i).id));
        pager(groups.size()>JournalQueries.PAGE_SIZE);
    }
    private void group(){
        long id=page.args.getLong("id");MemoryGroup g=page.db.journalDao().group(id);
        if(g==null){rows().add(JournalRow.empty("Collection unavailable","This group is no longer in your archive."));return;}
        rows().add(JournalRow.heading(g.kind,g.title,g.startTime==null?null:JournalDates.date(g.startTime)+" – "+JournalDates.date(g.endTime)));
        rows().add(JournalRow.action("Add an experience","groupAdd"));
        for(JournalQueries.Choice t:repo.groupTrips(id))rows().add(JournalRow.link(t.title,"Travel journal","trip",t.id));
        JournalQueries.Filter f=new JournalQueries.Filter();f.group=id;f.offset=page.args.getInt("offset");
        if(!page.cards(f,true))rows().add(JournalRow.text("An open collection","Choose an experience to begin."));
        rows().add(JournalRow.link("Edit "+g.kind.toLowerCase(Locale.ROOT),null,"groupEdit",id));
        rows().add(JournalRow.link("Delete "+g.kind.toLowerCase(Locale.ROOT),"Keeps its experiences and media","groupDelete",id));
    }
    private void recap(){
        int field=page.args.getInt("period",Calendar.MONTH);long date=page.args.getLong("day",page.now);
        long from=JournalDates.periodStart(date,field),to=JournalDates.shift(from,field,1);
        String period=field==Calendar.YEAR?"Year":field==Calendar.MONTH?"Month":"Day";
        rows().add(JournalRow.heading("Life recaps",period+" in memories.",JournalDates.date(from)+(field==Calendar.DATE?"":" – "+JournalDates.date(to-1))));
        rows().add(JournalRow.link("Choose period",period,"recapPeriod",0));rows().add(JournalRow.link("Choose date",JournalDates.date(date),"recapDate",0));
        String summary=repo.recap(from,to,0);
        if(summary==null){rows().add(JournalRow.empty("An unwritten recap","There are no captured experiences in this period."));return;}
        rows().add(JournalRow.text("Looking back",summary));JournalQueries.Filter f=new JournalQueries.Filter();f.from=from;f.until=to;f.offset=page.args.getInt("offset");page.cards(f,true);
    }
    private void pager(boolean more){
        if(page.args.getInt("offset")>0)rows().add(JournalRow.link("Previous page",null,"pageBack",0));
        if(more)rows().add(JournalRow.link("Next page",null,"pageNext",0));
    }
}
