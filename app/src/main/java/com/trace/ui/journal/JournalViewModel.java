package com.trace.ui.journal;

import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.trace.TraceApp;
import com.trace.data.db.ActivityDatabase;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class JournalViewModel extends AndroidViewModel {
    final MutableLiveData<List<JournalRow>> rows=new MutableLiveData<>();
    final MutableLiveData<Boolean> databaseReady=new MutableLiveData<>();
    private final AtomicInteger generation=new AtomicInteger();
    private final Handler main=new Handler(Looper.getMainLooper());
    public JournalViewModel(@NonNull Application app) {super(app);}

    void load(Bundle request) {
        int token=generation.incrementAndGet();
        Bundle snapshot=new Bundle(request);
        TraceApp app=getApplication();
        app.getBackgroundTaskExecutor().execute(() -> {
            if(generation.get()!=token) return;
            List<JournalRow> page;
            boolean opened=false;
            try {
                ActivityDatabase db=ActivityDatabase.getDatabase(app);
                page=new JournalPages(app,db).read(snapshot);
                opened=true;
            } catch(RuntimeException e) {
                android.util.Log.e("TraceJournal","Unable to open journal page",e);
                page=Arrays.asList(JournalRow.empty("This page couldn’t open","Your saved journal is still on this device."),JournalRow.action("Try again","reload"));
            }
            List<JournalRow> result=page;
            boolean watch = opened;
            main.post(() -> {
                if(generation.get()!=token) return;
                rows.setValue(result);
                if(watch && databaseReady.getValue()==null) databaseReady.setValue(true);
            });
        });
    }
    @Override protected void onCleared() {generation.incrementAndGet();main.removeCallbacksAndMessages(null);}
}
