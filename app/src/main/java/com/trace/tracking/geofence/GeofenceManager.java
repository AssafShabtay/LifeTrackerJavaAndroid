package com.trace.tracking.geofence;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.content.ContextCompat;

import com.trace.data.model.Place;
import com.trace.tracking.receiver.GeofenceBroadcastReceiver;
import com.trace.util.ErrorLogger;
import com.trace.util.Logger;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;

public class GeofenceManager {
    private static final String TAG = "GeofenceManager";
    private final GeofencingClient geofencingClient;
    private final Context context;
    private PendingIntent geofencePendingIntent;

    public GeofenceManager(Context context) {
        this.context = context;
        this.geofencingClient = LocationServices.getGeofencingClient(context);
    }

    public void addGeofence(Place place) {
        addGeofence("place_" + place.getId(), place.getLat(), place.getLng(), 75f);
    }

    public void addGeofence(String requestId, double lat, double lng, float radius) {
        if (com.trace.memory.engine.PrivatePlaces.contains(context, lat, lng) || !com.trace.memory.engine.CaptureControl.background(context)) return;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ErrorLogger.logError(context, TAG, "Fine location permission not granted, cannot add geofence.");
            return;
        }

        Geofence geofence = new Geofence.Builder()
                .setRequestId(requestId)
                .setCircularRegion(lat, lng, radius)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER |
                        Geofence.GEOFENCE_TRANSITION_EXIT |
                        Geofence.GEOFENCE_TRANSITION_DWELL)
                .setLoiteringDelay(120000) // 2 minutes to confirm stay
                .build();

        GeofencingRequest request = new GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofence(geofence)
                .build();

        geofencingClient.addGeofences(request, getGeofencePendingIntent())
                .addOnSuccessListener(aVoid -> Logger.saveLog(context, "Geofence added: " + requestId))
                .addOnFailureListener(e -> ErrorLogger.logError(context, TAG, "Failed to add geofence: " + requestId, e));
    }

    public void removeAll() {
        try { geofencingClient.removeGeofences(getGeofencePendingIntent()); }
        catch (SecurityException ignored) { /* Permission was revoked while the service was running. */ }
    }

    private PendingIntent getGeofencePendingIntent() {
        if (geofencePendingIntent != null) {
            return geofencePendingIntent;
        }
        Intent intent = new Intent(context, GeofenceBroadcastReceiver.class);
        intent.setAction(GeofenceBroadcastReceiver.ACTION_GEOFENCE_UPDATE);
        intent.setPackage(context.getPackageName());
        geofencePendingIntent = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        return geofencePendingIntent;
    }
}