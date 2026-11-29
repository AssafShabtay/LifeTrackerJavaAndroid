package com.trace.ui.journal;

import android.app.Dialog;
import android.content.DialogInterface;
import android.media.MediaRecorder;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;

public final class VoiceRecorderDialog extends DialogFragment {
    private MediaRecorder recorder;
    private File file;
    private boolean usable,kept;
    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        if(state!=null&&state.getString("path")!=null) {file=new File(state.getString("path"));usable=file.length()>0;}
        return new MaterialAlertDialogBuilder(requireContext()).setTitle("Voice memory")
                .setMessage(usable?"Your recording is ready.":"Tap Record to begin.").setNegativeButton("Cancel",(dialog,which)->discard())
                .setPositiveButton(usable?"Keep recording":"Record",null).create();
    }
    @Override public void onStart() {super.onStart();AlertDialog dialog=(AlertDialog)requireDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                if(usable) {kept=true;Bundle result=new Bundle();result.putString("uri",MemoryCapture.uri(requireContext(),file).toString());
                    getParentFragmentManager().setFragmentResult("voice",result);dismiss();return;}
                if(recorder!=null) {stop();dialog.setMessage(usable?"Your recording is ready.":"The recording was too short. Try again.");}
                else {
                    file=MemoryCapture.newFile(requireContext(),".m4a");recorder=new MediaRecorder();
                    recorder.setAudioSource(MediaRecorder.AudioSource.MIC);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);recorder.setOutputFile(file.getPath());
                    recorder.prepare();recorder.start();dialog.setMessage("Recording…");
                }
            } catch(Exception e) {stop();dialog.setMessage("The microphone is unavailable.");}
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(usable?"Keep recording":recorder!=null?"Stop recording":"Record");
        });
        if(usable){dialog.setMessage("Your recording is ready.");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Keep recording");}
    }
    private void stop() {if(recorder==null)return;try {recorder.stop();usable=true;}catch(RuntimeException ignored){usable=false;}
        finally{recorder.release();recorder=null;if(!usable&&file!=null)file.delete();}}
    @Override public void onSaveInstanceState(@NonNull Bundle out){stop();super.onSaveInstanceState(out);if(usable)out.putString("path",file.getPath());}
    @Override public void onStop(){stop();super.onStop();}
    private void discard(){stop();if(file!=null&&!kept)file.delete();}
    @Override public void onCancel(@NonNull DialogInterface dialog){discard();super.onCancel(dialog);}
}
