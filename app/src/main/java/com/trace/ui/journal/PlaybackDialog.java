package com.trace.ui.journal;

import android.app.Dialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.VideoView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.trace.R;

public final class PlaybackDialog extends DialogFragment {
    private VideoView player;
    private Button toggle;
    private TextView status;
    private int position;
    private boolean ready;
    private boolean finished;

    static void open(JournalFragment host, Uri uri, boolean voice) {
        Bundle args = new Bundle();
        args.putString("uri",uri.toString());
        args.putBoolean("voice",voice);
        PlaybackDialog dialog = new PlaybackDialog();
        dialog.setArguments(args);
        dialog.show(host.getChildFragmentManager(),"playback");
    }

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle saved) {
        View content = android.view.LayoutInflater.from(requireContext()).inflate(R.layout.journal_playback,null);
        player = content.findViewById(R.id.playback_surface);
        toggle = content.findViewById(R.id.playback_toggle);
        status = content.findViewById(R.id.playback_status);
        boolean voice = requireArguments().getBoolean("voice");
        if (voice) player.getLayoutParams().height = 1;
        position = saved == null ? 0 : saved.getInt("position");
        toggle.setOnClickListener(v -> {
            if (!ready) return;
            if (player.isPlaying()) {
                player.pause();
                toggle.setText("Play");
            } else {
                if (finished) player.seekTo(0);
                finished = false;
                player.start();
                toggle.setText("Pause");
            }
        });
        return new MaterialAlertDialogBuilder(requireContext())
                .setTitle(voice ? "Voice memory" : "Video").setView(content).setPositiveButton("Close",null).create();
    }

    @Override public void onStart() {
        super.onStart();
        ready = false;
        toggle.setEnabled(false);
        toggle.setText("Play");
        status.setText("Opening recording…");
        player.setOnPreparedListener(mp -> {
            ready = true;
            toggle.setEnabled(true);
            if (position > 0) player.seekTo(position);
            status.setText(android.text.format.DateUtils.formatElapsedTime(Math.max(0,mp.getDuration())/1000));
        });
        player.setOnCompletionListener(mp -> {
            finished = true;
            position = 0;
            toggle.setText("Replay");
        });
        player.setOnErrorListener((mp,what,extra) -> {
            ready = false;
            toggle.setEnabled(false);
            status.setText("This recording is unavailable or its format cannot be played.");
            return true;
        });
        player.setVideoURI(Uri.parse(requireArguments().getString("uri")));
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("position",ready && !finished ? player.getCurrentPosition() : position);
    }

    @Override public void onStop() {
        if (ready && !finished) position = player.getCurrentPosition();
        ready = false;
        player.stopPlayback();
        super.onStop();
    }
}
