package com.trace.memory.engine;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.room.InvalidationTracker;
import androidx.work.*;
import com.trace.TraceApp;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.JournalSql;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class JournalWorker extends Worker {
    private static final String JOB="trace-journal-index";
    public JournalWorker(@NonNull Context c,@NonNull WorkerParameters p) {super(c,p);}

    public static void schedule(TraceApp app) {
        WorkManager wm=WorkManager.getInstance(app);
        wm.enqueueUniquePeriodicWork("trace-journal-refresh", ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(JournalWorker.class,30,TimeUnit.MINUTES).build());
        app.getBackgroundTaskExecutor().execute(() -> {
            ActivityDatabase db=ActivityDatabase.getDatabase(app);
            try {
                db.getOpenHelper().getWritableDatabase();
                db.getInvalidationTracker().addObserver(new InvalidationTracker.Observer("still_locations","movement_activities") {
                    @Override public void onInvalidated(@NonNull Set<String> tables) { kick(app); }
                });
            } catch (RuntimeException e) {
                Log.e("TraceJournal","Could not open the archive for capture updates",e);
            }
            kick(app);
        });
    }
    public static void kick(Context c) {
        WorkManager.getInstance(c).enqueueUniqueWork(JOB,ExistingWorkPolicy.KEEP,new OneTimeWorkRequest.Builder(JournalWorker.class).build());
    }

    @NonNull @Override public Result doWork() {
        Context ctx=getApplicationContext();
        ActivityDatabase db=ActivityDatabase.getDatabase(ctx);
        MediaLibrary media=new MediaLibrary(ctx,db);
        Set<Long> visits=CaptureControl.liveRecords(ctx,false), movements=CaptureControl.liveRecords(ctx,true);
        ExperienceEngine engine=new ExperienceEngine(db,new EpisodeGrouper.Rules(),visits,movements);
        long now=System.currentTimeMillis();
        try {
            if(!getInputData().getBoolean("continuation",false)) {
                db.runInTransaction(() -> {
                    JournalSql sql=new JournalSql(db);
                    for (long id : visits) sql.execute("INSERT OR IGNORE INTO capture_days SELECT startTimeDate/? FROM still_locations WHERE id=? AND startTimeDate IS NOT NULL AND endTimeDate IS NULL",CaptureQueue.DAY,id);
                    for (long id : movements) sql.execute("INSERT OR IGNORE INTO capture_days SELECT startTimeDate/? FROM movement_activities WHERE id=? AND startTimeDate IS NOT NULL AND endTimeDate IS NULL",CaptureQueue.DAY,id);
                });
            }
            for(int n=0;n<24&&!isStopped();n++) {
                Long bucket=engine.processNext(now);
                if(bucket==null) break;
                TripDetector.refresh(ctx,db,bucket*CaptureQueue.DAY);
                long from=JournalDates.day(bucket*CaptureQueue.DAY);
                long until=JournalDates.next((bucket+1)*CaptureQueue.DAY-1);
                long last=new JournalSql(db).number("SELECT max(endTime) FROM experiences WHERE hidden=0 AND startTime>=? AND startTime<?",from,until);
                media.scanRange(from,Math.max(until,last+1));
            }
            boolean moreMedia=media.scanNew();
            if(!isStopped() && (moreMedia || db.journalDao().nextBucket()!=null)) {
                Data input=new Data.Builder().putBoolean("continuation",true).build();
                WorkManager.getInstance(ctx).enqueueUniqueWork(JOB,ExistingWorkPolicy.APPEND_OR_REPLACE,
                        new OneTimeWorkRequest.Builder(JournalWorker.class).setInputData(input).build());
            }
            return Result.success();
        } catch(RuntimeException e) {
            Log.e("TraceJournal","Could not update the journal",e);
            return Result.retry();
        }
    }
}
