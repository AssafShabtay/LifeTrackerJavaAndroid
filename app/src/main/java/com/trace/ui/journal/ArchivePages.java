package com.trace.ui.journal;

import android.Manifest;
import android.content.SharedPreferences;
import android.os.Build;
import com.trace.data.model.Place;
import com.trace.memory.data.*;
import com.trace.memory.engine.*;

final class ArchivePages {
    static void read(JournalPages p) {
        if("captureSettings".equals(p.args.getString("page"))){capture(p);return;}
        ArchiveStatistics s=new ArchiveStatistics(p.db);SharedPreferences prefs=MediaLibrary.settings(p.ctx);
        String name=prefs.getString("profile","");
        p.rows.add(JournalRow.heading("You",name.isEmpty()?"Your archive.":name,s.first>0?"Remembering since "+JournalDates.date(s.first):"Your life, remembered."));
        p.rows.add(JournalRow.link("Archive name",name.isEmpty()?"Personal archive":name,"profile",0));
        if(s.experiences>0||s.first>0){
            p.rows.add(JournalRow.section("In these pages"));
            String counts=count(s.experiences,"experience")+" · "+count(s.days,"day")+" captured\n"+count(s.places,"place")+" · "+count(s.trips,"travel journal");
            if(s.cities>0)counts+=" · "+s.cities+(s.cities==1?" city":" cities");
            if(s.countries>0)counts+=" · "+s.countries+(s.countries==1?" country":" countries");
            p.rows.add(JournalRow.text(null,counts));
        }
        p.rows.add(JournalRow.section("Capture and privacy"));
        p.rows.add(JournalRow.link("Capture sources",CaptureControl.label(p.ctx),"captureSettings",0));
        p.rows.add(JournalRow.link("Permissions and notifications",null,"permissions",0));
        p.rows.add(JournalRow.section("Archive settings"));
        p.rows.add(JournalRow.link("Appearance",null,"appearance",0));
        p.rows.add(JournalRow.link("Import LifeTracker history","Read a local database backup from the former app","legacyImport",0));
        p.rows.add(JournalRow.link("Export a memory","Preview one memory and save its text on this device","export",0));
        long backup=new LocalRecovery(p.ctx,p.db).savedAt();
        p.rows.add(JournalRow.link("On-device backup",backup==0?"Create a private recovery point":"Last saved "+JournalDates.date(backup)+" · "+JournalDates.clock(backup),"backup",0));
        if(backup!=0)p.rows.add(JournalRow.link("Recover from backup","Recover missing records from this device","recover",0));
        p.rows.add(JournalRow.link("Erase data on this device",null,"erase",0));
    }
    private static String count(long n,String word){return n+" "+word+(n==1?"":"s");}
    private static void capture(JournalPages p){
        SharedPreferences prefs=MediaLibrary.settings(p.ctx);
        p.rows.add(JournalRow.heading("Capture sources","What Trace keeps.",null));
        p.rows.add(JournalRow.link(CaptureControl.enabled(p.ctx)?"Pause location capture":"Enable location capture",CaptureControl.label(p.ctx),"location",0));
        p.rows.add(JournalRow.link("Movement recognition",CaptureControl.motion(p.ctx)?"Enabled":"Off","motion",0));
        p.rows.add(JournalRow.link("Sleep segments",CaptureControl.sleep(p.ctx)?"Enabled":"Off","sleep",0));
        if(Build.VERSION.SDK_INT>=29)p.rows.add(JournalRow.link("Background location",CaptureControl.background(p.ctx)?"Allowed":"Allow restart and geofence events away from the app","background",0));
        String access="Off";
        if(prefs.getBoolean("library",false)){
            if(!MediaLibrary.readable(p.ctx))access="Access needed";
            else if(Build.VERSION.SDK_INT>=34 && !(CaptureControl.granted(p.ctx,Manifest.permission.READ_MEDIA_IMAGES)&&CaptureControl.granted(p.ctx,Manifest.permission.READ_MEDIA_VIDEO))) access="Selected library access";
            else access="Enabled";
        }
        p.rows.add(JournalRow.link("Photo and video matching",access,"library",0));
        p.rows.add(JournalRow.section("Locations"));
        long id=prefs.getLong("home",0);Place home=id==0?p.db.placeDao().getHomePlace():p.db.placeDao().getPlaceById(id);
        p.rows.add(JournalRow.link("Familiar home place",home==null?"Choose a place for trip suggestions":new DiscoveryRepository(p.db).label(home.getId()),"homePlace",0));
        p.rows.add(JournalRow.link("Private places","Exclude future coordinates within 200 m of selected places","privatePlaces",0));
        p.rows.add(JournalRow.text("Place matching","Trace matches visits to nearby saved places on this device. You can name a place in Explore."));
    }
}
