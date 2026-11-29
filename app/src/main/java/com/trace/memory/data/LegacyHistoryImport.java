package com.trace.memory.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.util.LongSparseArray;
import com.trace.data.db.ActivityDatabase;
import java.io.*;
import java.security.MessageDigest;
import java.util.UUID;

/** Reads a user-selected, local LifeTracker database. All writes go to this installation's Room database. */
public final class LegacyHistoryImport extends JournalSql {
    private static final String V4="9926ac55a8caaa679bc5d8cbea7a3ea0";
    private static final String V5="00cc004d985c3c582d62f775d5487a44";
    private final Context context;
    private final LongSparseArray<Long> places=new LongSparseArray<>(),moves=new LongSparseArray<>();
    public LegacyHistoryImport(Context context,ActivityDatabase db){super(db);this.context=context.getApplicationContext();}

    public int read(Uri document)throws Exception{
        String authority=document.getAuthority();
        if(!"content".equals(document.getScheme())||!("com.android.externalstorage.documents".equals(authority)||"com.android.providers.downloads.documents".equals(authority)))
            throw new IllegalArgumentException("Choose a database file from this device’s storage.");
        File copy=File.createTempFile("legacy-history-",".db",context.getCacheDir());
        try{
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(InputStream in=context.getContentResolver().openInputStream(document);OutputStream out=new FileOutputStream(copy)){
                if(in==null)throw new IOException("Cannot open the selected file.");
                byte[] buffer=new byte[65536];long available=copy.getUsableSpace()-16*1024*1024;
                for(int n;(n=in.read(buffer))!=-1;){available-=n;if(available<0)throw new IOException("Insufficient space for import.");hash.update(buffer,0,n);out.write(buffer,0,n);}
            }
            String key="legacy-"+android.util.Base64.encodeToString(hash.digest(),android.util.Base64.NO_WRAP);
            return readCopy(copy,key);
        }finally{copy.delete();}
    }
    int readCopy(File copy,String key){
        try(SQLiteDatabase old=SQLiteDatabase.openDatabase(copy.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS)){
            int version=old.getVersion();
            if(version!=4&&version!=5)throw new IllegalArgumentException("Choose a version 4 or 5 LifeTracker database.");
            for(String table:new String[]{"room_master_table","places","still_locations","movement_activities","route_points"}) requireTable(old,table);
            if(version==5)requireTable(old,"sleep_session");
            try(Cursor c=old.rawQuery("SELECT identity_hash FROM room_master_table WHERE id=42",null)){
                if(!c.moveToFirst()||!(version==4?V4:V5).equals(c.getString(0)))throw new IllegalArgumentException("The file has an unrecognized LifeTracker schema.");
            }
            return db.runInTransaction(()->{
                if(number("SELECT count(*) FROM import_references WHERE snapshotId=?",key)>0)return 0;
                int added=0;
                try(Cursor c=old.rawQuery("SELECT id,name,address,lat,lng,category,icon,color,geofencePlaceId FROM places",null)){
                    while(c.moveToNext()){
                        ContentValues v=values(c);long source=v.getAsLong("id");v.remove("id");
                        long id=number("SELECT id FROM places WHERE lat=? AND lng=? LIMIT 1",v.getAsDouble("lat"),v.getAsDouble("lng"));
                        if(id==0){if(v.get("geofencePlaceId")!=null)clearProviderLabels(v);id=insert("places",v);added++;}
                        places.put(source,id);
                    }
                }
                try(Cursor c=old.rawQuery("SELECT id,activityTypeName,startLat,startLng,endLat,endLng,startTimeDate,endTimeDate FROM movement_activities",null)){
                    while(c.moveToNext()){
                        ContentValues v=values(c);long source=v.getAsLong("id");v.remove("id");
                        if(v.get("startTimeDate")==null)continue;
                        long id=number("SELECT id FROM movement_activities WHERE startTimeDate=? AND activityTypeName IS ? AND startLat IS ? AND startLng IS ? LIMIT 1",
                                v.get("startTimeDate"),v.get("activityTypeName"),v.get("startLat"),v.get("startLng"));
                        if(id==0){
                            if(v.get("endTimeDate")==null){
                                try(Cursor last=old.rawQuery("SELECT max(timestamp) FROM route_points WHERE movementActivityId=?",new String[]{""+source})){
                                    last.moveToFirst();v.put("endTimeDate",Math.max(v.getAsLong("startTimeDate"),last.getLong(0)));
                                }
                            }
                            id=insert("movement_activities",v);added++;
                        }
                        moves.put(source,id);
                    }
                }
                try(Cursor c=old.rawQuery("SELECT lat,lng,startTimeDate,endTimeDate,wasSupposedToBeActivity,placeId,placeName,category,icon,color,isStop,placeAddress,geofencePlaceId FROM still_locations",null)){
                    while(c.moveToNext()){
                        ContentValues v=values(c);if(v.get("startTimeDate")==null)continue;
                        if(v.get("placeId")!=null)v.put("placeId",places.get(v.getAsLong("placeId")));
                        if(v.get("geofencePlaceId")!=null||v.get("placeId")!=null&&number("SELECT count(*) FROM places WHERE id=? AND geofencePlaceId IS NOT NULL",v.get("placeId"))>0)clearProviderLabels(v);
                        if(number("SELECT id FROM still_locations WHERE startTimeDate=? AND lat IS ? AND lng IS ? LIMIT 1",v.get("startTimeDate"),v.get("lat"),v.get("lng"))!=0)continue;
                        if(v.get("endTimeDate")==null)v.put("endTimeDate",v.getAsLong("startTimeDate"));
                        insert("still_locations",v);added++;
                    }
                }
                try(Cursor c=old.rawQuery("SELECT movementActivityId,lat,lng,timestamp FROM route_points ORDER BY movementActivityId,timestamp",null)){
                    while(c.moveToNext()){
                        ContentValues v=values(c);Long movement=moves.get(v.getAsLong("movementActivityId"));if(movement==null)continue;
                        v.put("movementActivityId",movement);
                        if(number("SELECT id FROM route_points WHERE movementActivityId=? AND timestamp=? AND lat=? AND lng=? LIMIT 1",movement,v.get("timestamp"),v.get("lat"),v.get("lng"))==0){insert("route_points",v);added++;}
                    }
                }
                if(version==5)try(Cursor c=old.rawQuery("SELECT startTime,endTime FROM sleep_session",null)){
                    while(c.moveToNext()){ContentValues v=values(c);
                        if(number("SELECT id FROM sleep_session WHERE startTime IS ? AND endTime IS ? LIMIT 1",v.get("startTime"),v.get("endTime"))==0){insert("sleep_session",v);added++;}
                    }
                }
                execute("INSERT INTO import_references(snapshotId,restoredAt) VALUES(?,?)",key,System.currentTimeMillis());return added;
            });
        }
    }
    private static void requireTable(SQLiteDatabase db,String name){
        try(Cursor c=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",new String[]{name})){
            if(!c.moveToFirst())throw new IllegalArgumentException("A required LifeTracker table is missing.");
        }
    }
    private static ContentValues values(Cursor c){
        ContentValues v=new ContentValues(c.getColumnCount());
        for(int i=0;i<c.getColumnCount();i++){String key=c.getColumnName(i);switch(c.getType(i)){
            case Cursor.FIELD_TYPE_NULL -> v.putNull(key);
            case Cursor.FIELD_TYPE_INTEGER -> v.put(key,c.getLong(i));
            case Cursor.FIELD_TYPE_FLOAT -> v.put(key,c.getDouble(i));
            case Cursor.FIELD_TYPE_STRING -> v.put(key,c.getString(i));
            default -> throw new IllegalArgumentException("Unexpected data in this backup.");
        }}
        return v;
    }
    private static void clearProviderLabels(ContentValues v){
        for(String key:new String[]{"name","address","category","icon","placeName","placeAddress"})if(v.containsKey(key))v.putNull(key);
    }
    private long insert(String table,ContentValues v){return db.getOpenHelper().getWritableDatabase().insert(table,SQLiteDatabase.CONFLICT_ABORT,v);}
}
