package com.trace.tracking.location;
import com.trace.tracking.geofence.GeofenceUtilsManager;

import static com.trace.tracking.location.ActivityTrackingUtils.STILL_RADIUS_THRESHOLD;
import static com.trace.tracking.location.ActivityTrackingUtils.isValidAccuracy;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;
import androidx.core.app.ActivityCompat;

import com.trace.data.db.ActivityDao;
import com.trace.data.model.RoutePoint;
import com.trace.data.model.StillLocation;
import com.trace.util.ErrorLogger;
import com.trace.util.Logger;
import com.google.android.gms.location.DetectedActivity;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.gms.tasks.Tasks;

import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class LocationProvider {
    private static final String TAG = "LocationProvider";
    private final Context context;
    private final FusedLocationProviderClient fusedLocationClient;
    private final ActivityDao dao;
    private final ExecutorService databaseWriteExecutor;
    private final GeofenceUtilsManager geofenceUtilsManager;

    private LocationCallback routeLocationCallback;
    private LocationCallback stillLocationCallback;
    private volatile boolean isRequestingStillLocationUpdates = false;
    private static final long LINGER_TIME_THRESHOLD_MS = 10 * 60 * 1000;

    private volatile boolean excludedFix;
    boolean excludedFix() { return excludedFix; }

    private Location anchorLocation = null;
    private long anchorLocationTime = 0;
    private final LocationService locationService;
    public LocationProvider(Context context,
                                FusedLocationProviderClient fusedLocationClient,
                                ActivityDao dao,
                                ExecutorService databaseWriteExecutor,
                                GeofenceUtilsManager geofenceUtilsManager,
    LocationService locationService) {
        this.context = context;
        this.fusedLocationClient = fusedLocationClient;
        this.dao = dao;
        this.databaseWriteExecutor = databaseWriteExecutor;
        this.geofenceUtilsManager = geofenceUtilsManager;
        this.locationService = locationService;
    }

    public boolean isRequestingStillLocationUpdates() {
        return isRequestingStillLocationUpdates;
    }
    void startRouteUpdates() {
        if (routeLocationCallback != null) return;

        LocationRequest locationRequest = new LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 30000) // 30 seconds
                .setMinUpdateIntervalMillis(10000) // 10 seconds
                .setMaxUpdateDelayMillis(60000) // 60 seconds
                .build();

        routeLocationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {

                Location currentLocation = locationResult.getLastLocation();
                if (com.trace.memory.engine.PrivatePlaces.allowed(context, currentLocation)) {
                    long currentTime = currentLocation.getTime();

                    // Initialize the anchor point
                    if (anchorLocation == null) {
                        anchorLocation = currentLocation;
                        anchorLocationTime = currentTime;
                    }
                    else {

                        // Check distance from the anchor point
                        float distance = currentLocation.distanceTo(anchorLocation);

                        // Check if the user is inside the stationary radius
                        if (distance <= STILL_RADIUS_THRESHOLD) {
                            // User is still within the stationary radius,  check the time.
                            if (currentTime - anchorLocationTime >= LINGER_TIME_THRESHOLD_MS) {
                                // if user is still for over 10 minutes, stop tracking
                                Logger.saveLog(context, "User lingered for over 10 minutes. Stopping tracking.");

                                Date endTime = new Date(currentTime);
                                databaseWriteExecutor.execute(() -> {
                                    Set<Integer> activeMovementTypes = new HashSet<>(LocationService.currentMovementTrackingIds.keySet());
                                    for (Integer activityType : activeMovementTypes) {
                                        locationService.endMovementTracking(activityType, endTime);
                                    }
                                    locationService.startStillTracking(endTime);
                                    locationService.updateCurrentActivityType(DetectedActivity.STILL);
                                });

                                stopRouteUpdates();
                                return;
                            }
                        } else {
                            // User moved outside the radius. Reset the anchor point and timer.
                            anchorLocation = currentLocation;
                            anchorLocationTime = currentTime;
                        }
                    }
                }
                databaseWriteExecutor.execute(() -> {
                    // Insert the route point
                    for (Location location : locationResult.getLocations()) {
                        if (!com.trace.memory.engine.PrivatePlaces.allowed(context, location)) continue;
                        for (Long movementId : LocationService.currentMovementTrackingIds.values()) {
                            RoutePoint point = new RoutePoint();
                            point.setMovementActivityId(movementId);
                            point.setLat(location.getLatitude());
                            point.setLng(location.getLongitude());
                            point.setTimestamp(location.getTime());
                            dao.insertRoutePoint(point);
                        }
                    }
                });
            }
        };

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, routeLocationCallback, Looper.getMainLooper());
        } catch (SecurityException e) {
            ErrorLogger.logError(context, TAG, "Location permission missing", e);
            stopRouteUpdates();
            Intent PermIntent = new Intent("com.trace.PERMISSION_REVOKED").setPackage(context.getPackageName());;
            context.sendBroadcast(PermIntent);

        }
    }

    void stopRouteUpdates() {
        if (routeLocationCallback != null) {
            fusedLocationClient.removeLocationUpdates(routeLocationCallback);
            routeLocationCallback = null;
            // Reset anchor location and time
            anchorLocation = null;
            anchorLocationTime = 0;
        }
    }

    // Start frequent location updates for still activities without a location to find their location
    void startFrequentStillLocationUpdates() {
        if (stillLocationCallback != null) return;
        if (LocationService.currentStillTrackingId == null) return;

        Logger.saveLog(context, "Starting frequent still location updates");

        LocationRequest locationRequest = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 30000) // Every 5 seconds
                .setMinUpdateIntervalMillis(20000) // 20 seconds
                .setMaxUpdateDelayMillis(90000) // 1 min and 30 seconds
                .build();

        stillLocationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                databaseWriteExecutor.execute(() -> {
                    for (Location location : locationResult.getLocations()) {
                        if (!com.trace.memory.engine.PrivatePlaces.allowed(context, location)) continue;
                        Long stillId = LocationService.currentStillTrackingId;
                        if (stillId != null && location.hasAccuracy() && location.getAccuracy() <= STILL_RADIUS_THRESHOLD) {
                            StillLocation still = dao.getStillLocationById(stillId);
                            if (still != null && (still.getLat() == null || still.getLng() == null)) {
                                still.setLat(location.getLatitude());
                                still.setLng(location.getLongitude());

                                // try to find a place for the still
                                geofenceUtilsManager.findPlaceAndUpdateStill(location, still);

                                dao.updateStillLocation(still);

                                String msg = String.format(Locale.US, "DB Update from frequentStillLocation: Updated still %d with location [%.6f, %.6f]", still.getId(), still.getLat(), still.getLng());
                                Logger.saveLog(context, msg);

                                stopFrequentStillLocationUpdates(); // Stop updates once location is acquired
                                return;
                            }
                        }
                    }
                });
            }
        };

        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, stillLocationCallback, Looper.getMainLooper());
            isRequestingStillLocationUpdates = true;
        } catch (SecurityException e) {
            ErrorLogger.logError(context, TAG, "Location permission missing for frequent still updates", e);
            Logger.saveLog(context, "Location permission missing for frequent still updates");
            Intent PermIntent = new Intent("com.trace.PERMISSION_REVOKED").setPackage(context.getPackageName());;
            context.sendBroadcast(PermIntent);
            stopFrequentStillLocationUpdates();
        }
    }

    // Stop frequent location updates for still activities
    void stopFrequentStillLocationUpdates() {
        if (stillLocationCallback != null && isRequestingStillLocationUpdates) {
            Logger.saveLog(context, TAG + ": Stopping frequent still location updates");
            fusedLocationClient.removeLocationUpdates(stillLocationCallback);
            stillLocationCallback = null;
            isRequestingStillLocationUpdates = false;
        }
    }


    @WorkerThread
    Location getLocationOnceBlocking() {
        Location loc;

        // Try High Accuracy
        loc = tryCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, 12);

        //Try Balanced Accuracy
        if (!isValidAccuracy(loc, STILL_RADIUS_THRESHOLD)) {
            String msg = String.format(TAG + ": High accuracy failed or too inaccurate. Trying Balanced Power...");
            Logger.saveLog(context, msg);
            loc = tryCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 8);
        }

        //Fallback to Last Known Location
        if (!isValidAccuracy(loc, STILL_RADIUS_THRESHOLD * 1.6f)) {
            String msg = String.format(TAG + ": Fresh locations failed. Attempting getLastLocation fallback.");
            Logger.saveLog(context, msg);
            Location lastKnown = getLastKnownLocation();
            if (lastKnown != null) {
                loc = lastKnown;
            }
        }

        excludedFix = loc != null && com.trace.memory.engine.PrivatePlaces.contains(context, loc.getLatitude(), loc.getLongitude());
        return !excludedFix && com.trace.memory.engine.CaptureControl.enabled(context) ? loc : null;
    }

    @WorkerThread
    private Location getLastKnownLocation() {
        try {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED && ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return null;
            }
            return Tasks.await(
                    fusedLocationClient.getLastLocation(),
                    5,
                    TimeUnit.SECONDS
            );
        } catch (Exception e) {
            String msg = TAG + ": Exception in getLastLocation";
            ErrorLogger.logError(context, TAG, msg, e);
            Logger.saveLog(context, msg);
        }
        return null;
    }

    @WorkerThread
    private Location tryCurrentLocation(int priority, long timeout) {
        CancellationTokenSource cancellationTokenSource = new CancellationTokenSource();
        try {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED && ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                Intent PermIntent = new Intent("com.trace.LOCATION_PERMISSION_REVOKED").setPackage(context.getPackageName());;
                context.sendBroadcast(PermIntent);

                return null;
            }
            return Tasks.await(
                    fusedLocationClient.getCurrentLocation(priority, cancellationTokenSource.getToken()),
                    timeout,
                    TimeUnit.SECONDS
            );
        } catch (TimeoutException e) {
            String msg = String.format(TAG + ": getCurrentLocation timed out for priority: " + priority);
            ErrorLogger.logError(context, TAG, msg, e);
            Logger.saveLog(context, msg);
            cancellationTokenSource.cancel();
        } catch (Exception e) {
            String msg = String.format(TAG + ": Exception in getCurrentLocation");
            ErrorLogger.logError(context, TAG, msg, e);
            Logger.saveLog(context, msg);
            cancellationTokenSource.cancel();
        }
        return null;
    }






}