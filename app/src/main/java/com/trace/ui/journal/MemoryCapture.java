package com.trace.ui.journal;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import com.trace.memory.data.Experience;
import com.trace.memory.engine.MediaLibrary;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class MemoryCapture {
    private final JournalFragment host;
    private final ActivityResultLauncher<Uri> camera;
    private final ActivityResultLauncher<PickVisualMediaRequest> picker;
    private final ActivityResultLauncher<String> microphone;
    private String pendingCamera;
    MemoryCapture(JournalFragment host) {
        this.host=host;
        camera=host.registerForActivityResult(new ActivityResultContracts.TakePicture(),ok->{
            if(pendingCamera==null)return;
            File file=new File(pendingCamera);pendingCamera=null;
            if(ok) assets(Collections.singletonList(uri(host.requireContext(),file)),null); else file.delete();
        });
        picker=host.registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(25),uris->{if(!uris.isEmpty()) assets(uris,null);});
        microphone=host.registerForActivityResult(new ActivityResultContracts.RequestPermission(),granted->{
            if(granted) record();else host.permissionDenied(Manifest.permission.RECORD_AUDIO);
        });
    }
    void restore(Bundle state) {if(state!=null)pendingCamera=state.getString("camera");}
    void store(Bundle state) {state.putString("camera",pendingCamera);}
    void menu() {
        host.options("Add memory",new String[]{"Write a note","Take a photograph","Choose photos or videos","Record a voice memory","Create an experience","Personal milestone"},i->{
            switch(i) {
                case 0 -> editor("note");
                case 1 -> photograph();
                case 2 -> picker.launch(new PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo.INSTANCE).build());
                case 3 -> {if(host.requireContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED)record();
                    else host.confirm("Record a voice memory","Trace uses the microphone while you record. The recording stays in your archive.","Continue",()->microphone.launch(Manifest.permission.RECORD_AUDIO));}
                case 4 -> editor("entry");
                case 5 -> editor("milestone");
            }
        });
    }
    private void record() {new VoiceRecorderDialog().show(host.getChildFragmentManager(),"voice");}
    static File newFile(Context c,String suffix) throws IOException {
        File folder=new File(c.getFilesDir(),"keepsakes");
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Cannot open capture folder");
        return File.createTempFile("memory-",suffix,folder);
    }
    static Uri uri(Context c,File file) {return FileProvider.getUriForFile(c,c.getPackageName()+".memories",file);}
    private void photograph() {
        Context c=host.requireContext();
        host.work(()->newFile(c,".jpg"),file->{
            try {pendingCamera=file.getAbsolutePath();camera.launch(uri(c,file));}
            catch(RuntimeException e) {file.delete();pendingCamera=null;host.notice("No camera app is available. You can choose an existing photograph.");}
        });
    }
    void editor(String mode) {
        long at=host.captureTime(),owner=host.owner();
        host.work(()->{
            Bundle args=new Bundle();args.putString("mode",mode);args.putLong("start",at);args.putLong("end",at);
            if(mode.equals("note")) association(args,owner!=0?owner:host.repo().suggest(at,null,null));
            return args;
        },b->MemoryEditor.show(host,b));
    }
    private void association(Bundle args,long id) {
        if(id==0)return;
        Experience e=host.database().journalDao().experience(id);
        if(e!=null) {args.putLong("owner",id);args.putString("ownerName",e.title);}
    }
    void assets(List<Uri> uris,String kind) {
        Context c=host.requireContext().getApplicationContext();
        long owner=host.owner(),fallback=System.currentTimeMillis();
        host.work(()->{
            Bundle args=new Bundle();args.putString("mode","attachments");args.putString("kind",kind);
            ArrayList<String> values=new ArrayList<>(),kinds=new ArrayList<>();long[] times=new long[uris.size()];
            long first=Long.MAX_VALUE,last=Long.MIN_VALUE,shared=-1;
            MediaLibrary library=new MediaLibrary(c,host.database());
            for(int i=0;i<uris.size();i++){
                Uri uri=uris.get(i);
                try {c.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);} catch(SecurityException ignored) {}
                long time=fallback;String type=kind;Double lat=null,lng=null;
                if(type==null) {MediaLibrary.Asset a=library.inspect(uri,fallback);time=a.time;type=a.kind;lat=a.lat;lng=a.lng;}
                long match=owner!=0?owner:host.repo().suggest(time,lat,lng);
                shared=shared==-1?match:shared==match?match:0;
                values.add(uri.toString());kinds.add(type);times[i]=time;first=Math.min(first,time);last=Math.max(last,time);
            }
            args.putLong("start",first);args.putLong("end",last);args.putStringArrayList("uris",values);args.putStringArrayList("kinds",kinds);args.putLongArray("times",times);
            association(args,shared);return args;
        },args->MemoryEditor.show(host,args));
    }
}
