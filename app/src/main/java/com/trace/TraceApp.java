package com.trace;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.trace.util.ErrorLogger;
import com.trace.util.Logger;

public class TraceApp extends Application {

    private final ExecutorService backgroundWriteExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService backgroundTaskExecutor = Executors.newFixedThreadPool(4);


    @Override
    public void onCreate() {
        super.onCreate();

        SharedPreferences preferences = getSharedPreferences("MyPrefs", Context.MODE_PRIVATE);
        int currentMode = preferences.getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        AppCompatDelegate.setDefaultNightMode(currentMode);
        com.trace.memory.engine.JournalWorker.schedule(this);
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            Logger.saveLog(getApplicationContext(), "FATAL CRASH: " + throwable.getMessage() + throwable.fillInStackTrace()+ throwable.getCause());
            ErrorLogger.logError(getApplicationContext(), "FATAL CRASH", throwable.getMessage(), throwable);
            if (previous != null) previous.uncaughtException(thread, throwable);
        });
    }

    public ExecutorService getBackgroundWriteExecutor() {
        return backgroundWriteExecutor;
    }

    public ExecutorService getBackgroundTaskExecutor() {
        return backgroundTaskExecutor;
    }
}