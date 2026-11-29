package com.trace.memory.engine;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import com.trace.data.model.Place;
import java.util.HashSet;
import java.util.Set;

/** Private areas are held locally so location callbacks can filter samples before any write or lookup. */
public final class PrivatePlaces {
    public static final double RADIUS_METERS=200;
    private static final String KEY="private_areas";
    private PrivatePlaces() {}
    private static Set<String> areas(Context c){return MediaLibrary.settings(c).getStringSet(KEY,java.util.Collections.emptySet());}
    private static String key(Place p){return p.getId()+","+p.getLat()+","+p.getLng();}
    public static boolean marked(Context c,Place p){return areas(c).contains(key(p));}
    public static synchronized void mark(Context c,Place p,boolean value){
        SharedPreferences prefs=MediaLibrary.settings(c);
        Set<String> copy=new HashSet<>(areas(c));
        if(value)copy.add(key(p));else copy.remove(key(p));
        prefs.edit().putStringSet(KEY,copy).apply();
    }
    public static java.util.List<Place> entered(Context c){
        java.util.List<Place> result=new java.util.ArrayList<>();
        for(String value:areas(c)) {
            String[] parts=value.split(",");
            if(parts.length==3 && "0".equals(parts[0])) {
                Place place=new Place();place.setLat(Double.parseDouble(parts[1]));place.setLng(Double.parseDouble(parts[2]));result.add(place);
            }
        }
        return result;
    }
    public static boolean contains(Context c,double lat,double lng){
        for(String entry:areas(c)){
            String[] fields=entry.split(",");
            if(fields.length==3 && EpisodeGrouper.meters(lat,lng,Double.parseDouble(fields[1]),Double.parseDouble(fields[2]))<=RADIUS_METERS)return true;
        }
        return false;
    }
    public static boolean allowed(Context c,Location fix) {
        return CaptureControl.enabled(c)&&fix!=null&&!contains(c,fix.getLatitude(),fix.getLongitude());
    }
}
