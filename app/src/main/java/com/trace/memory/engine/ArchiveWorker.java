package com.trace.memory.engine;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.*;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.LocalRecovery;

/** Creates or recovers an app-private, on-device recovery point. */
public final class ArchiveWorker extends Worker {
    public static final String JOB="trace-private-recovery";
    public ArchiveWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}
    public static void enqueue(Context c,boolean recover){
        Data data=new Data.Builder().putBoolean("recover",recover).build();
        WorkManager.getInstance(c).enqueueUniqueWork(JOB,ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ArchiveWorker.class).setInputData(data).build());
    }
    @NonNull @Override public Result doWork(){
        Context c=getApplicationContext();
        try{
            LocalRecovery backup=new LocalRecovery(c,ActivityDatabase.getDatabase(c));
            String message;
            if(getInputData().getBoolean("recover",false)){
                message=backup.restore()?"Recovered saved records on this device.":"There are no missing records to recover.";
                JournalWorker.kick(c);
            }else{backup.save();message="On-device recovery point saved.";}
            return Result.success(new Data.Builder().putString("message",message).build());
        }catch(Exception e){
            android.util.Log.e("TraceRecovery","Could not finish local recovery operation",e);
            return Result.failure(new Data.Builder().putString("message","Couldn’t finish. Check available device storage and try again.").build());
        }
    }
}
