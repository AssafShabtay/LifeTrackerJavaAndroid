package com.trace.memory;

import android.content.*;
import android.net.Uri;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.trace.data.db.ActivityDatabase;
import com.trace.data.model.Place;
import com.trace.memory.data.*;
import com.trace.memory.engine.*;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ArchivePrivacyTest {
    private Context isolated(){
        Context base=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String prefix="test-"+UUID.randomUUID()+"-";
        return new ContextWrapper(base){
            @Override public Context getApplicationContext(){return this;}
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return base.getSharedPreferences(prefix+name,mode);}
        };
    }
    @Test public void localRecoveryBringsBackRemovedMemoryAndKeepsLaterEdits() throws Exception {
        Context context=isolated();
        ActivityDatabase db=Room.inMemoryDatabaseBuilder(context,ActivityDatabase.class).addCallback(CaptureQueue.CALLBACK).build();
        try{
            MemoryRepository repo=new MemoryRepository(db);
            long a=repo.save(0,"Original",null,"Memory",300,300),b=repo.save(0,"Before",null,"Memory",400,400);
            repo.addItem(a,"note","Recovered note",null,300,false);
            long removed = repo.addItem(b,"note","Later removed",null,400,false);
            LocalRecovery backup=new LocalRecovery(context,db);backup.save();assertTrue(backup.savedAt()>0);
            repo.removeItem(removed);
            repo.delete(a);repo.save(b,"After",null,"Memory",400,400);
            assertTrue(backup.restore());assertFalse(backup.restore());
            assertEquals("Original",repo.require(a).title);assertEquals("After",repo.require(b).title);
            assertTrue(db.journalDao().items(b).isEmpty());
            assertEquals("Recovered note",db.journalDao().items(a).get(0).body);
            repo.delete(a);
            assertTrue(backup.restore());
            assertEquals("Original",repo.require(a).title);
            assertFalse(backup.restore());
        }finally{
            String snapshot=context.getSharedPreferences("journal_recovery",0).getString("id",null);
            if(snapshot!=null){context.deleteDatabase("journal-recovery-"+snapshot);new java.io.File(context.getNoBackupFilesDir(),"journal-recovery-"+snapshot).delete();}
            db.close();
        }
    }
    @Test public void exportPreviewContainsOnlySelectedEntryTextAndRejectsRemoteProvider()throws Exception{
        Context context=isolated();ActivityDatabase db=Room.inMemoryDatabaseBuilder(context,ActivityDatabase.class).build();
        try{
            MemoryRepository repo=new MemoryRepository(db);
            long id=repo.save(0,"My entry","Description","Memory",10,20);repo.save(0,"Other entry",null,"Memory",30,40);
            repo.addItem(id,"note","My note",null,12,false);repo.addItem(id,"image",null,"content://private/photo",13,false);
            String preview=MemoryTextExport.preview(db,id);
            assertTrue(preview.contains("My entry"));assertTrue(preview.contains("My note"));assertFalse(preview.contains("Other entry"));assertFalse(preview.contains("content://"));
            try{MemoryTextExport.savePreview(context,Uri.parse("content://example.invalid/destination"),preview);fail();}
            catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("device"));}
        }finally{db.close();}
    }
    @Test public void privatePlaceRadiusIsReversible(){
        Context c=isolated();Place p=new Place();p.setId(4);p.setLat(10);p.setLng(20);
        PrivatePlaces.mark(c,p,true);assertTrue(PrivatePlaces.contains(c,10.0001,20));assertFalse(PrivatePlaces.contains(c,11,20));
        PrivatePlaces.mark(c,p,false);assertFalse(PrivatePlaces.contains(c,10,20));
    }
}
