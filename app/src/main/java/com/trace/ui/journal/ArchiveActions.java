package com.trace.ui.journal;

import android.Manifest;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatDelegate;
import com.trace.data.model.Place;
import com.trace.memory.data.*;
import com.trace.memory.engine.*;
import com.trace.util.PermissionManager;
import java.util.*;

final class ArchiveActions {
    private final JournalFragment host;
    private final ActivityResultLauncher<String[]> permissions;
    private final ActivityResultLauncher<Intent> export;
    private final ActivityResultLauncher<Intent> legacyImport;
    private String pending="";
    private long exportId;
    private String previewHash;
    ArchiveActions(JournalFragment host){
        this.host=host;
        permissions=host.registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),result->{
            PermissionManager pm=new PermissionManager(host.requireActivity());for(String p:result.keySet())pm.markPermissionRequested(p);
            switch(pending){
                case "location","notification" -> enableLocation();
                case "motion" -> setMotion();
                case "library" -> enableLibrary();
                case "background" -> {if(!CaptureControl.background(ctx()))host.permissionDenied(Manifest.permission.ACCESS_BACKGROUND_LOCATION);else updateService();}
            }
            host.refresh();
        });
        legacyImport=host.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
            if(result.getResultCode()!=android.app.Activity.RESULT_OK||result.getData()==null)return;
            Uri document=result.getData().getData();if(document==null)return;
            Context context=ctx();
            host.work(()->new LegacyHistoryImport(context,host.database()).read(document),count->{
                JournalWorker.kick(context);
                host.notice(count==0?"These records are already in your archive.":count+" historical records imported.");
                host.refresh();
            });
        });
        export=host.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
            if(result.getResultCode()!=android.app.Activity.RESULT_OK||result.getData()==null)return;
            Uri uri=result.getData().getData();if(uri==null)return;
            Context c=ctx();long id=exportId;String hash=previewHash;
            host.work(()->{
                String preview=MemoryTextExport.preview(host.database(),id);
                if(!digest(preview).equals(hash))throw new IllegalArgumentException("This memory changed. Preview it again before exporting.");
                MemoryTextExport.savePreview(c,uri,preview);return true;
            },ok->host.notice("Memory saved on this device."));
        });
    }
    private Context ctx(){return host.requireContext().getApplicationContext();}
    private SharedPreferences prefs(){return MediaLibrary.settings(ctx());}
    void save(Bundle b){b.putString("permissionAction",pending);b.putLong("exportId",exportId);b.putString("previewHash",previewHash);}
    void restore(Bundle b){if(b!=null){pending=b.getString("permissionAction","");exportId=b.getLong("exportId");previewHash=b.getString("previewHash");}}
    private void request(String purpose,String... list){
        pending=purpose;PermissionManager pm=new PermissionManager(host.requireActivity());
        if(pm.isAnyPermanentlyDenied(list)&&!purpose.equals("library")){pm.openAppSettings();return;}
        Runnable ask=()->permissions.launch(list);
        if(pm.shouldShowRationale(list))host.confirm("Allow this capture source?","Android permission is needed to collect the source you selected.","Continue",ask);
        else ask.run();
    }
    void handle(String command){
        Context c=ctx();
        switch(command){
            case "profile" -> JournalForms.input(host.requireContext(),"Archive name","Your name",prefs().getString("profile",""),text->{prefs().edit().putString("profile",text).apply();host.refresh();});
            case "appearance" -> host.options("Appearance",new String[]{"Follow device","Light","Dark"},i->{
                int mode=new int[]{AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,AppCompatDelegate.MODE_NIGHT_NO,AppCompatDelegate.MODE_NIGHT_YES}[i];
                c.getSharedPreferences("MyPrefs",0).edit().putInt("theme_mode",mode).apply();AppCompatDelegate.setDefaultNightMode(mode);
            });
            case "location" -> {
                if(CaptureControl.enabled(c)){CaptureControl.pause(c);host.refresh();}
                else host.confirm("Turn on automatic capture?","Trace saves visits and routes on this device. A persistent notification shows when capture is active. You can pause it here.","Enable",()->{
                    if(!CaptureControl.granted(c,Manifest.permission.ACCESS_FINE_LOCATION))request("location",Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION);
                    else enableLocation();
                });
            }
            case "motion" -> {
                if(CaptureControl.motion(c)){prefs().edit().putBoolean("motion",false).apply();updateService();host.refresh();}
                else if(!CaptureControl.enabled(c))host.notice("Enable location capture first.");
                else if(Build.VERSION.SDK_INT>=29&&!CaptureControl.granted(c,Manifest.permission.ACTIVITY_RECOGNITION))request("motion",Manifest.permission.ACTIVITY_RECOGNITION);
                else setMotion();
            }
            case "sleep" -> {
                if(!CaptureControl.motion(c))host.notice("Enable movement recognition first.");
                else {prefs().edit().putBoolean("sleep",!CaptureControl.sleep(c)).apply();updateService();host.refresh();}
            }
            case "background" -> {
                if(!CaptureControl.enabled(c)){host.notice("Enable foreground location capture first.");return;}
                host.confirm("Background location","Allow all the time to resume capture after restart and receive geofence events while Trace is closed.","Continue",()->{
                    if(Build.VERSION.SDK_INT==29&&!CaptureControl.background(c))request("background",Manifest.permission.ACCESS_BACKGROUND_LOCATION);
                    else new PermissionManager(host.requireActivity()).openAppSettings();
                });
            }
            case "permissions" -> host.options("Android settings",new String[]{"App permissions","Notifications"},i->{
                if(i==0||Build.VERSION.SDK_INT<26)new PermissionManager(host.requireActivity()).openAppSettings();
                else host.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()));
            });
            case "library" -> host.options("Photo and video matching",new String[]{"Choose library access","Pause automatic matching"},i->{
                if(i==1){prefs().edit().putBoolean("library",false).apply();host.refresh();return;}
                host.confirm("Match photos and videos?","Trace reads authorized timestamps and available coordinates on this device. You can also choose individual files manually.","Choose access",()->{
                    if(Build.VERSION.SDK_INT>=34)request("library",Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
                    else if(Build.VERSION.SDK_INT>=33)request("library",Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO);
                    else request("library",Manifest.permission.READ_EXTERNAL_STORAGE);
                });
            });
            case "homePlace" -> host.work(()->host.repo().places(0),choices->host.choose("Familiar home place",choices,p->{
                prefs().edit().putLong("home",p.id).apply();
                host.work(()->{host.database().runInTransaction(()->host.repo().execute("INSERT OR IGNORE INTO capture_days SELECT DISTINCT startTimeDate/86400000 FROM still_locations WHERE startTimeDate IS NOT NULL"));JournalWorker.kick(c);return true;},ok->host.refresh());
            }));
            case "privatePlaces" -> host.options("Private places",new String[]{"Choose a visited place","Enter a private location","Remove an entered location"},i->{
                if(i==0)handle("choosePrivatePlace");
                else if(i==1)JournalForms.input(host.requireContext(),"Exclude a location","Latitude, longitude","",value->{
                    try {
                        String[] parts=value.split(",");
                        if(parts.length!=2)throw new NumberFormatException();
                        double lat=Double.parseDouble(parts[0].trim()),lng=Double.parseDouble(parts[1].trim());
                        if(!Double.isFinite(lat)||!Double.isFinite(lng)||Math.abs(lat)>90||Math.abs(lng)>180)throw new NumberFormatException();
                        Place place=new Place();place.setLat(lat);place.setLng(lng);
                        PrivatePlaces.mark(c,place,true);updateService();host.notice("Future coordinates within 200 metres will be omitted.");
                    } catch(NumberFormatException e){host.notice("Enter a latitude from −90 to 90 and longitude from −180 to 180.");}
                });
                else {
                    java.util.List<Place> entries=PrivatePlaces.entered(c);
                    if(entries.isEmpty()){host.notice("There are no manually entered private places.");return;}
                    String[] names=new String[entries.size()];for(int n=0;n<names.length;n++) names[n]=entries.get(n).getLat()+"°, "+entries.get(n).getLng()+"°";
                    host.options("Resume a location",names,n->host.confirm("Resume capture here?",names[n],"Resume",()->{PrivatePlaces.mark(c,entries.get(n),false);updateService();}));
                }
            });
            case "choosePrivatePlace" -> host.work(()->{
                List<JournalQueries.Choice> choices=new ArrayList<>();DiscoveryRepository repo=new DiscoveryRepository(host.database());
                for(Place p:host.database().placeDao().getAllPlaces())choices.add(new JournalQueries.Choice(p.getId(),(PrivatePlaces.marked(c,p)?"Excluded · ":"")+repo.label(p.getId())));
                return choices;
            },choices->host.choose("Private places",choices,item->host.work(()->host.database().placeDao().getPlaceById(item.id),p->{
                boolean mark=!PrivatePlaces.marked(c,p);host.confirm(mark?"Exclude this place?":"Resume this place?",mark?"Future location fixes within 200 metres will be omitted. Existing memories are kept.":"Allow location capture around this place again.",mark?"Exclude":"Resume",()->{PrivatePlaces.mark(c,p,mark);updateService();host.refresh();});
            })));
            case "legacyImport" -> host.confirm("Import a LifeTracker backup?","Choose a local version 4 or 5 database. Trace adds its visits, journeys and recorded rest while preserving existing journal entries.","Choose local database",()->
                    legacyImport.launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true)));
            case "backup" -> host.confirm("Save a recovery point?","Keep a private copy of your records and Trace-created media on this device. This replaces the previous recovery point. Uninstalling Trace clears it.","Save on device",()->ArchiveWorker.enqueue(c,false));
            case "recover" -> host.confirm("Recover saved records?","Restore missing records, deleted experiences and private media from this device’s recovery point. Your newer entries and edits are kept.","Recover",()->ArchiveWorker.enqueue(c,true));
            case "export" -> host.discovery.selectExperience("Choose one memory to export",id->host.work(()->MemoryTextExport.preview(host.database(),id),preview->{
                host.confirm("Export this memory as plain text?",preview,"Choose local file",()->{
                    exportId=id;previewHash=digest(preview);
                    export.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                            .putExtra(Intent.EXTRA_LOCAL_ONLY,true).putExtra(Intent.EXTRA_TITLE,"Trace-memory.txt"));
                });
            }));
            case "erase" -> host.confirm("Erase this device’s archive?","In Android settings, open Storage and choose Clear storage. This removes Trace’s visits, routes, notes, private media, recovery point and settings. Photos in your device library are kept.","Open Android settings",()->new PermissionManager(host.requireActivity()).openAppSettings());
        }
    }
    private static String digest(String text){
        try{return android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP);}
        catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private void enableLocation(){
        Context c=ctx();
        if(!CaptureControl.granted(c,Manifest.permission.ACCESS_FINE_LOCATION)){host.permissionDenied(Manifest.permission.ACCESS_FINE_LOCATION);return;}
        if(Build.VERSION.SDK_INT>=33&&!CaptureControl.granted(c,Manifest.permission.POST_NOTIFICATIONS)){
            if("notification".equals(pending)){host.permissionDenied(Manifest.permission.POST_NOTIFICATIONS);return;}
            request("notification",Manifest.permission.POST_NOTIFICATIONS);return;
        }
        prefs().edit().putBoolean("location",true).apply();CaptureControl.start(c);host.refresh();
    }
    private void setMotion(){Context c=ctx();if(Build.VERSION.SDK_INT>=29&&!CaptureControl.granted(c,Manifest.permission.ACTIVITY_RECOGNITION)){host.permissionDenied(Manifest.permission.ACTIVITY_RECOGNITION);return;}
        prefs().edit().putBoolean("motion",true).apply();updateService();host.refresh();}
    private void enableLibrary(){
        if(!MediaLibrary.readable(ctx())){host.permissionDenied(Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE);return;}
        prefs().edit().putBoolean("library",true).remove("image_added").remove("image_id").remove("video_added").remove("video_id").apply();
        JournalWorker.kick(ctx());host.refresh();
    }
    private void updateService(){
        if(CaptureControl.enabled(ctx())) {
            try{androidx.core.content.ContextCompat.startForegroundService(ctx(),new Intent(ctx(),com.trace.tracking.location.LocationService.class).setAction("com.trace.REFRESH_SOURCES"));}
            catch(RuntimeException e){host.notice("Capture will resume when Android allows it.");}
        }
    }
}
