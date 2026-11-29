package com.trace.ui.journal;

import android.content.Context;
import android.os.Bundle;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.*;
import com.trace.memory.engine.JournalDates;
import java.util.ArrayList;
import java.util.List;

/** Maps archive read models to editorial sections. Queries run on the ViewModel executor. */
class JournalPages {
    final Context ctx;
    final ActivityDatabase db;
    final MemoryRepository repo;
    final List<JournalRow> rows=new ArrayList<>();
    final long now=System.currentTimeMillis();
    Bundle args;

    JournalPages(Context ctx,ActivityDatabase db) {this.ctx=ctx;this.db=db;repo=new MemoryRepository(db);}
    List<JournalRow> read(Bundle state) {
        args=state;
        switch(args.getString("page","today")) {
            case "today" -> today();
            case "experience" -> detail(args.getLong("id"));
            case "explore","search","world","place","forgotten","anniversary","chapters","collections","group","recap","milestones" ->
                    new DiscoveryPages(this).read(args.getString("page"));
            case "trips" -> TravelPages.list(this);
            case "trip" -> TravelPages.detail(this);
            case "you","captureSettings" -> ArchivePages.read(this);
            default -> throw new IllegalArgumentException("Unknown journal page");
        }
        return rows;
    }

    /** Today's story. Earlier days are browsed in the Timeline tab (HomeFragment). */
    private void today() {
        long from=JournalDates.day(now), until=JournalDates.next(now);
        rows.add(JournalRow.heading(JournalDates.heading(now),"Today, so far.",null));
        rows.add(JournalRow.action("＋  Add memory","capture"));
        rows.add(JournalRow.section("Day journal"));
        JournalQueries.Filter f=new JournalQueries.Filter();
        f.offset=args.getInt("offset");f.from=from;f.until=until;f.oldestFirst=true;
        boolean populated=cards(f,false);
        if(!populated) {
            boolean processing=repo.number("SELECT count(*) FROM capture_days WHERE bucket BETWEEN ? AND ?",from/86400000L,(until-1)/86400000L)>0;
            if(processing) rows.add(JournalRow.text("Gathering the day","Trace is connecting the records captured today."));
            else if(repo.rawCount(from,until)>0) rows.add(JournalRow.text("A few traces","Activity was recorded today. Open Timeline to see each visit and route."));
            else rows.add(JournalRow.empty("A page for today.","Keep a thought, a photograph, or a moment from today. You can also turn on automatic capture in You."));
        }
        if(populated && repo.number("SELECT count(*) FROM experiences WHERE hidden=0 AND startTime<? AND endTime>=?",until,from)>=2) {
            rows.add(JournalRow.section("Daily recap"));rows.add(JournalRow.text("The day in brief",repo.recap(from,until,0)));
        }
    }
    boolean cards(JournalQueries.Filter f,boolean groupDays) {
        long[] trail = args.getLongArray("entryPages");
        if (trail != null && trail.length >= 2) {
            f.afterStart = trail[trail.length - 2];
            f.afterId = trail[trail.length - 1];
        }
        List<JournalQueries.Card> page=repo.cards(f); long previous=Long.MIN_VALUE;
        for(int i=0;i<Math.min(page.size(),JournalQueries.PAGE_SIZE);i++) {
            JournalQueries.Card c=page.get(i);long day=JournalDates.day(c.start);
            if(groupDays && previous!=day) rows.add(JournalRow.section(JournalDates.date(day)));
            previous=day;
            String caption=JournalDates.span(c.start,c.end)+(c.place==null||c.place.equals(c.title)?"":" · "+c.place);
            if(c.media>0) caption+=" · "+c.media+(c.media==1?" photo/video":" photos/videos");
            if(c.body!=null&&!c.body.isEmpty()) caption+="\n"+c.body;
            rows.add(new JournalRow(JournalRow.Type.CARD,c.title,caption,c.category,"experience",c.id,c.cover));
        }
        if (f.afterStart != null) rows.add(JournalRow.link("Previous page",null,"entryBack",0));
        if (page.size() > JournalQueries.PAGE_SIZE) {
            JournalQueries.Card last = page.get(JournalQueries.PAGE_SIZE - 1);
            rows.add(JournalRow.nextEntries(last.start, last.id));
        }
        return !page.isEmpty();
    }

    private void detail(long id) {
        Experience e=db.journalDao().experience(id);
        if(e==null) {rows.add(JournalRow.empty("Experience unavailable","It may have been merged or removed."));return;}
        List<MemoryItem> items=db.journalDao().items(id);
        String cover=e.coverUri;
        if(cover==null) for(MemoryItem m:items) if("image".equals(m.kind)) {cover=m.uri;break;}
        if(cover!=null) rows.add(JournalRow.cover(cover));
        rows.add(JournalRow.heading(e.category,e.title,JournalDates.date(e.startTime)+" · "+JournalDates.span(e.startTime,e.endTime)));
        if(e.description!=null&&!e.description.isEmpty()) rows.add(JournalRow.text(null,e.description));
        if(!e.confirmed) rows.add(JournalRow.link("Confirm experience","Suggested from recorded activity","confirm",id));
        rows.add(JournalRow.action("Add to this memory","capture"));
        List<JournalQueries.Choice> places=repo.places(id);
        String movement=repo.movements(id);
        if(!places.isEmpty()||movement!=null) rows.add(JournalRow.section("Along the way"));
        for(JournalQueries.Choice p:places) rows.add(JournalRow.link(p.title,"Visited place","place",p.id));
        if(movement!=null) rows.add(JournalRow.text("Movement",movement));
        List<AtlasRepository.Point> coordinates=new AtlasRepository(db).points(id,0,Long.MIN_VALUE,Long.MAX_VALUE);
        if(!coordinates.isEmpty()) rows.add(JournalRow.map(coordinates));
        if(e.tripId!=null) {TravelJournal t=db.journalDao().trip(e.tripId);if(t!=null) rows.add(JournalRow.link(t.title,"Travel journal","trip",t.id));}
        for(JournalQueries.Choice g:repo.memberships(id)) rows.add(JournalRow.link(g.title,"In your archive","group",g.id));
        if(!items.isEmpty()) rows.add(JournalRow.section("Saved with this experience"));
        for(MemoryItem m:items) {
            String title=switch(m.kind) {case "image"->"Photograph";case "video"->"Video";case "voice"->"Voice memory";default->"Personal note";};
            if("image".equals(m.kind)) rows.add(new JournalRow(JournalRow.Type.CARD,title,JournalDates.date(m.capturedAt),null,"item",m.id,m.uri));
            else rows.add(JournalRow.link(title,m.body!=null?m.body:JournalDates.date(m.capturedAt),"item",m.id));
        }
        rows.add(JournalRow.section("Edit this experience"));
        rows.add(JournalRow.link("Edit title, notes and time",null,"edit",id));
        rows.add(JournalRow.link("Associated places",null,"places",id));
        rows.add(JournalRow.link("Choose a collection or chapter",null,"membership",id));
        rows.add(JournalRow.link("Choose a trip",null,"associateTrip",id));
        rows.add(JournalRow.link("Merge with another experience",null,"merge",id));
        if(e.endTime>e.startTime+60000) rows.add(JournalRow.link("Split at a time",null,"split",id));
        JournalQueries.Filter nearby=new JournalQueries.Filter();nearby.from=JournalDates.day(e.startTime);nearby.until=JournalDates.next(e.startTime);
        boolean related=false;
        for(JournalQueries.Card c:repo.cards(nearby)) if(c.id!=id) {
            if(!related) rows.add(JournalRow.section("Also on this day"));
            related=true;rows.add(JournalRow.link(c.title,JournalDates.clock(c.start),"experience",c.id));
        }
        rows.add(JournalRow.link("Delete experience",null,"delete",id));
    }
}
