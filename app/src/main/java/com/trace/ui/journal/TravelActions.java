package com.trace.ui.journal;

import android.content.Intent;
import android.os.Bundle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import com.trace.memory.data.*;
import com.trace.memory.engine.JournalDates;

final class TravelActions {
    private final JournalFragment host;
    private final ActivityResultLauncher<PickVisualMediaRequest> cover;
    TravelActions(JournalFragment host){
        this.host=host;
        cover=host.registerForActivityResult(new ActivityResultContracts.PickVisualMedia(),uri->{
            if(uri==null)return;
            long id=host.state.getLong("id");
            try{host.requireContext().getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
            host.change(()->repo().execute("UPDATE trips SET coverUri=? WHERE id=?",uri.toString(),id));
        });
    }
    private TravelRepository repo(){return new TravelRepository(host.database());}
    void handle(String command){
        long id=host.state.getLong("id");
        switch(command){
            case "newTrip" -> edit(null);
            case "editTrip" -> host.work(()->repo().requireTrip(id),this::edit);
            case "confirmTrip" -> host.change(()->repo().confirm(id));
            case "rejectTrip" -> host.confirm("Dismiss this suggested trip?","Trace will remember your choice. The experiences remain in your timeline.","Dismiss",()->host.work(()->{repo().reject(id);return true;},ok->host.getParentFragmentManager().popBackStack()));
            case "tripCover" -> cover.launch(new PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
            case "tripAdd" -> host.work(()->host.repo().near(repo().requireTrip(id).startTime,0),options->host.choose("Add an experience",options,c->
                    host.change(()->{repo().execute("UPDATE experiences SET tripId=?,tripLocked=1 WHERE id=?",id,c.id);host.repo().lock(c.id);})));
            case "tripMerge" -> host.work(()->repo().choices("SELECT id,title FROM trips WHERE status<>'rejected' AND id<>? ORDER BY startTime DESC",id),choices->
                    host.choose("Merge this trip with",choices,c->host.confirm("Merge travel journals?","Keep this title and combine the dates, notes and experiences from both journals.","Merge",()->host.change(()->repo().merge(id,c.id)))));
            case "tripSplit" -> host.work(()->repo().requireTrip(id),t->JournalForms.date(host.requireContext(),t.startTime+(t.endTime-t.startTime)/2,true,at->
                    JournalForms.input(host.requireContext(),"Second travel journal","Trip title",t.title,title->host.work(()->repo().split(id,at,title),second->host.open("trip",second)))));
        }
    }
    private void edit(TravelJournal trip){
        Bundle b=new Bundle();b.putString("mode","trip");
        long now=System.currentTimeMillis();b.putLong("start",JournalDates.day(now));b.putLong("end",JournalDates.next(now)-1);
        if(trip!=null){b.putLong("id",trip.id);b.putString("title",trip.title);b.putString("body",trip.notes);b.putString("destination",trip.destination);b.putLong("start",trip.startTime);b.putLong("end",trip.endTime);}
        MemoryEditor.show(host,b);
    }
}
