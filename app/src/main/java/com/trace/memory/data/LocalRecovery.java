package com.trace.memory.data;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.engine.CaptureQueue;
import java.io.*;
import java.util.*;

/** A recovery point in this installation's private storage. The live database is never replaced. */
public final class LocalRecovery {
    private static final String[] TABLES={"places","movement_activities","still_locations","route_points","sleep_session",
            "trips","experiences","memory_groups","memory_items","experience_visits","experience_movements","experience_places","group_entries","place_details","media_exclusions"};
    private final Context context;
    private final ActivityDatabase live;
    private final SharedPreferences prefs;
    public LocalRecovery(Context context,ActivityDatabase db) {
        this.context=context.getApplicationContext();live=db;prefs=this.context.getSharedPreferences("journal_recovery",0);
    }
    public long savedAt(){return prefs.getLong("created",0);}
    private String dbName(String id){return "journal-recovery-"+UUID.fromString(id);}
    private File mediaDir(String id){return new File(context.getNoBackupFilesDir(),dbName(id));}
    private ActivityDatabase open(String id){
        return Room.databaseBuilder(context,ActivityDatabase.class,dbName(id)).addMigrations(ActivityDatabase.FROM_4_TO_5)
                .addCallback(CaptureQueue.CALLBACK).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build();
    }
    public void save() throws IOException {
        String id=UUID.randomUUID().toString(),previous=prefs.getString("id",null);
        ActivityDatabase snapshot=open(id);
        boolean complete=false;
        try {
            live.runInTransaction(()->snapshot.runInTransaction(()->copyRows(live,snapshot,false)));
            File folder=mediaDir(id);
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Cannot create the private recovery folder.");
            List<String> assets=new JournalSql(snapshot).rows("SELECT uri FROM memory_items WHERE uri IS NOT NULL UNION SELECT coverUri FROM trips WHERE coverUri IS NOT NULL UNION SELECT coverUri FROM experiences WHERE coverUri IS NOT NULL",c->c.getString(0));
            for(String value:assets){
                Uri uri=Uri.parse(value);
                if(!(context.getPackageName()+".memories").equals(uri.getAuthority()))continue;
                File original=child(new File(context.getFilesDir(),"keepsakes"),uri.getLastPathSegment());
                if(original.isFile())copy(original,child(folder,original.getName()));
            }
            complete=prefs.edit().putString("id",id).putLong("created",System.currentTimeMillis()).commit();
            if(!complete)throw new IOException("Cannot publish the recovery point.");
        }finally{snapshot.close();if(!complete)discard(id);}
        if(previous!=null)discard(previous);
    }
    public boolean restore() throws IOException {
        String id=prefs.getString("id",null);
        if(id==null||!context.getDatabasePath(dbName(id)).isFile())throw new IOException("No recovery point is available.");
        ActivityDatabase snapshot=open(id);
        List<File> newlyRecovered=new ArrayList<>();
        boolean success=false;
        try{
            File target=new File(context.getFilesDir(),"keepsakes");
            if(!target.isDirectory()&&!target.mkdirs())throw new IOException("Cannot open private media storage.");
            File[] files=mediaDir(id).listFiles();
            if(files!=null)for(File asset:files){
                File local=child(target,asset.getName());
                if(local.exists())continue;
                File temporary=File.createTempFile("recover-",".part",target);
                try{copy(asset,temporary);if(!temporary.renameTo(local))throw new IOException("Cannot recover private media.");newlyRecovered.add(local);}
                finally{temporary.delete();}
            }
            int changed = live.runInTransaction(() -> copyRows(snapshot, live, true));
            success = true;
            return changed > 0 || !newlyRecovered.isEmpty();
        }finally{snapshot.close();if(!success)for(File f:newlyRecovered)f.delete();}
    }
    private static int copyRows(ActivityDatabase from,ActivityDatabase into,boolean recovery){
        int changed = 0;
        Set<Long> laterEdits = new HashSet<>();
        JournalSql live = new JournalSql(into);
        SupportSQLiteDatabase target=into.getOpenHelper().getWritableDatabase();
        for(String table:TABLES){
            try(Cursor cursor=from.query("SELECT * FROM "+table,null)){
                String[] columns=cursor.getColumnNames();
                while(cursor.moveToNext()){
                    ContentValues values=new ContentValues(columns.length);
                    for(int i=0;i<columns.length;i++)switch(cursor.getType(i)){
                        case Cursor.FIELD_TYPE_NULL -> values.putNull(columns[i]);
                        case Cursor.FIELD_TYPE_INTEGER -> values.put(columns[i],cursor.getLong(i));
                        case Cursor.FIELD_TYPE_FLOAT -> values.put(columns[i],cursor.getDouble(i));
                        default -> values.put(columns[i],cursor.getString(i));
                    }
                    if (recovery && values.containsKey("experienceId") && laterEdits.contains(values.getAsLong("experienceId"))) continue;
                    if(recovery && table.equals("experiences") && values.getAsInteger("hidden")==0) {
                        long id = values.getAsLong("id");
                        if (live.number("SELECT count(*) FROM experiences WHERE id=? AND hidden=0 AND customized=1 AND updated>?",id,values.getAsLong("updated")) != 0)
                            laterEdits.add(id);
                        // Only an explicit deletion tombstone is recoverable over an existing entry.
                        changed += target.update(table,SQLiteDatabase.CONFLICT_ABORT,values,"id=? AND hidden=1 AND customized=1 AND title=''",new Object[]{values.getAsLong("id")});
                    }
                    if(recovery && (table.equals("still_locations")||table.equals("movement_activities")) && values.get("endTimeDate")==null)
                        values.put("endTimeDate",values.getAsLong("startTimeDate"));
                    if (target.insert(table, recovery ? SQLiteDatabase.CONFLICT_IGNORE : SQLiteDatabase.CONFLICT_ABORT, values) != -1) changed++;
                }
            }
        }
        return changed;
    }
    private static File child(File parent,String name)throws IOException{
        if(name==null||!name.equals(new File(name).getName()))throw new IOException("Invalid recovery file.");
        File file=new File(parent,name).getCanonicalFile();
        if(!parent.getCanonicalFile().equals(file.getParentFile()))throw new IOException("Invalid recovery path.");
        return file;
    }
    private static void copy(File source,File target)throws IOException{
        try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(target)){
            byte[] buffer=new byte[65536];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);out.getFD().sync();
        }
    }
    private void discard(String id){
        context.deleteDatabase(dbName(id));File folder=mediaDir(id);File[] files=folder.listFiles();
        if(files!=null)for(File f:files)f.delete();folder.delete();
    }
}
