package com.trace.memory.engine;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.MutableLiveData;
import com.trace.tracking.location.LocationService;

public final class CaptureControl {
    private CaptureControl() {}
    private static volatile boolean running;
    public static final MutableLiveData<Boolean> active=new MutableLiveData<>(false);
    public static boolean granted(Context c,String p) {return c.checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    public static boolean enabled(Context c) {
        boolean locationGranted = granted(c, Manifest.permission.ACCESS_FINE_LOCATION);
        boolean notifGranted = Build.VERSION.SDK_INT < 33 || granted(c, Manifest.permission.POST_NOTIFICATIONS);
        boolean userSetting = MediaLibrary.settings(c).getBoolean("location", true);
        return locationGranted && notifGranted && userSetting;
    }
    public static boolean motion(Context c) {
        boolean activityGranted = Build.VERSION.SDK_INT < 29 || granted(c, Manifest.permission.ACTIVITY_RECOGNITION);
        boolean userSetting = MediaLibrary.settings(c).getBoolean("motion", true);
        return enabled(c) && userSetting && activityGranted;
    }
    public static boolean sleep(Context c) {return motion(c)&&MediaLibrary.settings(c).getBoolean("sleep",false);}
    public static boolean background(Context c) {return enabled(c)&&(Build.VERSION.SDK_INT<29||granted(c,Manifest.permission.ACCESS_BACKGROUND_LOCATION));}
    public static boolean canReceive(Context c) {return motion(c);}
    static java.util.Set<Long> liveRecords(Context c, boolean moving) {
        return running && enabled(c) ? LocationService.activeRecordIds(moving) : java.util.Collections.emptySet();
    }
    public static void status(boolean value) {running=value;active.postValue(value);}
    public static String label(Context c) {return enabled(c)?(running?"●  Capture active":"○  Capture waiting"):"○  Capture paused";}
    public static void start(Context c) {
        if(!enabled(c)||running)return;
        try {ContextCompat.startForegroundService(c,new Intent(c,LocationService.class));}
        catch(RuntimeException e){status(false);android.util.Log.w("TraceCapture","Could not start capture",e);}
    }
    public static void pause(Context c) {
        long at=System.currentTimeMillis();
        java.util.Set<Long> visits = liveRecords(c,false), movements = liveRecords(c,true);
        MediaLibrary.settings(c).edit().putBoolean("location",false).putLong("paused_at",at).apply();
        com.trace.TraceApp app=(com.trace.TraceApp)c.getApplicationContext();
        app.getBackgroundWriteExecutor().execute(()->{
            com.trace.data.db.ActivityDatabase db=com.trace.data.db.ActivityDatabase.getDatabase(app);
            db.runInTransaction(() -> {
                com.trace.memory.data.JournalSql records = new com.trace.memory.data.JournalSql(db);
                for (long id : visits) records.execute("UPDATE still_locations SET endTimeDate=? WHERE id=? AND endTimeDate IS NULL",at,id);
                for (long id : movements) records.execute("UPDATE movement_activities SET endTimeDate=? WHERE id=? AND endTimeDate IS NULL",at,id);
                records.execute("UPDATE still_locations SET endTimeDate=startTimeDate WHERE endTimeDate IS NULL AND startTimeDate<=?",at);
                records.execute("UPDATE movement_activities SET endTimeDate=max(startTimeDate,coalesce((SELECT max(timestamp) FROM route_points WHERE movementActivityId=movement_activities.id),startTimeDate)) WHERE endTimeDate IS NULL AND startTimeDate<=?",at);
            });
            com.trace.tracking.location.LocationService.clearSessionIds();
        });
        c.stopService(new Intent(c,LocationService.class));status(false);
    }
}
