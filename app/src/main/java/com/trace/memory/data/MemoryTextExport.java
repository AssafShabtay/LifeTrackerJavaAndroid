package com.trace.memory.data;

import android.content.Context;
import android.net.Uri;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.engine.JournalDates;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Export exactly the one journal text the user previewed, to Android's local storage provider. */
public final class MemoryTextExport {
    public static String preview(ActivityDatabase db,long id){
        return db.runInTransaction(()->{
            Experience e=new MemoryRepository(db).require(id);
            StringBuilder out=new StringBuilder(e.title).append("\n").append(JournalDates.date(e.startTime))
                    .append(" · ").append(JournalDates.span(e.startTime,e.endTime));
            if(e.description!=null&&!e.description.isEmpty())out.append("\n\n").append(e.description);
            for(MemoryItem item:db.journalDao().items(id))if("note".equals(item.kind)&&item.body!=null)out.append("\n\n").append(item.body);
            return out.append("\n").toString();
        });
    }
    public static void savePreview(Context context,Uri localDocument,String preview)throws IOException{
        if(!"content".equals(localDocument.getScheme())||!("com.android.externalstorage.documents".equals(localDocument.getAuthority())||
                "com.android.providers.downloads.documents".equals(localDocument.getAuthority())))
            throw new IllegalArgumentException("Choose Downloads or a folder on this device.");
        try(OutputStream out=context.getContentResolver().openOutputStream(localDocument,"wt")){
            if(out==null)throw new IOException("Cannot open the selected file.");
            out.write(preview.getBytes(StandardCharsets.UTF_8));
        }
    }
    private MemoryTextExport(){}
}
