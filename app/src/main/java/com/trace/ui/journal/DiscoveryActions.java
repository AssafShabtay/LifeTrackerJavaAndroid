package com.trace.ui.journal;

import android.os.Bundle;
import com.trace.memory.data.*;
import com.trace.memory.engine.JournalDates;
import java.util.*;

final class DiscoveryActions {
    private final JournalFragment host;
    DiscoveryActions(JournalFragment host){this.host=host;}
    private DiscoveryRepository repo(){return new DiscoveryRepository(host.database());}

    void handle(String command){
        long id=host.state.getLong("id"),now=System.currentTimeMillis();
        switch(command){
            case "searchInput" -> JournalForms.input(host.requireContext(),"Search memories","Place, date or words you remember",host.state.getString("query",""),query->{
                if("search".equals(host.state.getString("page"))){host.state.putString("query",query);host.resetPage();}
                else {Bundle args=JournalFragment.arguments("search",0);args.putString("query",query);host.open(args);}
            });
            case "worldRange" -> {
                String[] labels={"All time","Last month","Last year","Choose dates"};
                host.options("Map time range",labels,i->{
                    if(i==3){
                        JournalForms.date(host.requireContext(),now,false,from->JournalForms.date(host.requireContext(),Math.max(now,from),false,end->{
                            if(JournalDates.day(end)<JournalDates.day(from)){host.notice("Choose an end after the start.");return;}
                            range(JournalDates.day(from),JournalDates.next(end),JournalDates.date(from)+" – "+JournalDates.date(end));
                        }));
                    } else range(i==0?Long.MIN_VALUE:JournalDates.shift(now,i==1?Calendar.MONTH:Calendar.YEAR,-1),Long.MAX_VALUE,labels[i]);
                });
            }
            case "newChapter","newCollection" -> edit(null,command.equals("newChapter")?"Chapter":"Collection");
            case "groupEdit" -> host.work(()->host.database().journalDao().group(id),g->{if(g!=null)edit(g,g.kind);});
            case "groupAdd" -> selectExperience("Add an experience",e->host.change(()->repo().member(id,e,true)));
            case "groupDelete" -> host.confirm("Delete this group?","Its experiences, trips, notes and photographs stay in your archive.","Delete group",()->host.work(()->{
                host.database().runInTransaction(()->repo().execute("DELETE FROM memory_groups WHERE id=?",id));return true;
            },ok->host.getParentFragmentManager().popBackStack()));
            case "recapPeriod" -> host.options("Choose a recap",new String[]{"Day","Month","Year"},i->{host.state.putInt("period",new int[]{Calendar.DATE,Calendar.MONTH,Calendar.YEAR}[i]);host.resetPage();});
            case "recapDate" -> JournalForms.date(host.requireContext(),host.captureTime(),false,date->{host.state.putLong("day",date);host.resetPage();});
            case "placeLabel" -> host.work(()->host.database().journalDao().placeDetails(id),details->{
                String[] fields={"label","city","country"},names={"Name","City","Country"};
                host.options("Place details",names,i->{
                    String initial=details==null?"":i==0?details.label:i==1?details.city:details.country;
                    JournalForms.input(host.requireContext(),names[i],names[i],initial,name->host.change(()->repo().label(id,fields[i],name)));
                });
            });

        }
    }
    void selectExperience(String heading,java.util.function.LongConsumer done){
        JournalForms.input(host.requireContext(),heading,"Search by title, place or date","",query->{
            host.work(()->{
                if(query.isEmpty())return host.repo().near(System.currentTimeMillis(),0);
                JournalQueries.Filter f=new JournalQueries.Filter();com.trace.memory.engine.MemorySearch.apply(f,query,System.currentTimeMillis());
                List<JournalQueries.Choice> choices=new ArrayList<>();
                for(JournalQueries.Card c:host.repo().cards(f)) choices.add(new JournalQueries.Choice(c.id,c.title+" · "+JournalDates.date(c.start)));
                return choices;
            },choices->host.choose(heading,choices,c->done.accept(c.id)));
        });
    }
    private void range(long from,long until,String label){host.state.putLong("from",from);host.state.putLong("until",until);host.state.putString("range",label);host.resetPage();}
    private void edit(MemoryGroup g,String mode){
        long now=System.currentTimeMillis();Bundle args=new Bundle();args.putString("mode",mode);args.putLong("start",g==null||g.startTime==null?now:g.startTime);args.putLong("end",g==null||g.endTime==null?now:g.endTime);
        if(g!=null){args.putLong("id",g.id);args.putString("title",g.title);}MemoryEditor.show(host,args);
    }
}
