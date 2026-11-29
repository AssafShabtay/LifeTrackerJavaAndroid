package com.trace.memory;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.ExifInterface;
import android.net.Uri;
import androidx.core.content.FileProvider;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.MemoryRepository;
import com.trace.memory.engine.MediaLibrary;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MediaMetadataTest {
    @Test public void matchesSelectedPhotoUsingItsCaptureTimeAndGeography()throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir=new File(c.getFilesDir(),"keepsakes");dir.mkdirs();
        File src=File.createTempFile("metadata-test-",".jpg",dir);
        ActivityDatabase db=Room.inMemoryDatabaseBuilder(c,ActivityDatabase.class).build();
        try {
            Bitmap pixel=Bitmap.createBitmap(4,4,Bitmap.Config.ARGB_8888);
            try(OutputStream out=new FileOutputStream(src)){pixel.compress(Bitmap.CompressFormat.JPEG,90,out);}finally{pixel.recycle();}
            ExifInterface exif=new ExifInterface(src.getPath());
            String stamp="2025:02:06 12:15:00";exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL,stamp);
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE,"10/1,0/1,0/1");exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF,"N");
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE,"12/1,0/1,0/1");exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF,"E");exif.saveAttributes();
            Uri uri=FileProvider.getUriForFile(c,c.getPackageName()+".memories",src);
            MediaLibrary.Asset asset=new MediaLibrary(c,db).inspect(uri,23);
            long at=new SimpleDateFormat("yyyy:MM:dd HH:mm:ss",Locale.US).parse(stamp).getTime();
            assertEquals(at,asset.time);assertEquals(10,asset.lat,.001);
            MemoryRepository r=new MemoryRepository(db);
            long first=r.save(0,"First",null,"Visit",at-1000,at+1000);long second=r.save(0,"Overlapping",null,"Visit",at-1000,at+1000);
            db.runInTransaction(()->{r.execute("INSERT INTO still_locations(id,isStop,lat,lng) VALUES(2,0,10,12)");r.execute("INSERT INTO experience_visits(visitId,experienceId) VALUES(2,?)",first);});
            assertEquals(0,r.suggest(at,null,null));assertEquals(first,r.suggest(asset.time,asset.lat,asset.lng));
            db.runInTransaction(() -> {
                r.execute("INSERT INTO movement_activities(id,startLat,startLng,startTimeDate) VALUES(3,2,4,?)",at-3600_000);
                r.execute("INSERT INTO experience_movements(movementId,experienceId) VALUES(3,?)",second);
                r.execute("INSERT INTO route_points(movementActivityId,lat,lng,timestamp) VALUES(3,11,13,?)",at);
            });
            assertEquals(second,r.suggest(at,11d,13d));
            db.runInTransaction(() -> {
                r.execute("INSERT INTO places(id,lat,lng) VALUES(4,11,13)");
                r.setPlace(first,4,true);
            });
            assertEquals(0,r.suggest(at,11d,13d));
        } finally {db.close();src.delete();}
    }
}
