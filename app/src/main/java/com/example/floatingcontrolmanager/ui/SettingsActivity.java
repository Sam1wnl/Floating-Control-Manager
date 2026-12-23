package com.example.floatingcontrolmanager.ui;

import android.os.Bundle;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.floatingcontrolmanager.FloatingControlApplication;
import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.data.SettingsRepository;
import com.example.floatingcontrolmanager.model.OverlaySettings;

public final class SettingsActivity extends AppCompatActivity {
    private SettingsRepository repository;
    private Switch snapSwitch;
    private SeekBar opacitySeek;
    private TextView opacityLabel;
    private boolean rendering;
    private final SettingsRepository.Listener listener = (s, kind) -> render(s);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settings_root),(v,insets)->{
            Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
        repository=((FloatingControlApplication)getApplication()).getSettingsRepository();
        snapSwitch=findViewById(R.id.overlay_snap_switch);
        opacitySeek=findViewById(R.id.overlay_opacity_seek);
        opacityLabel=findViewById(R.id.overlay_opacity_label);
        opacitySeek.setMax(50);
        snapSwitch.setOnCheckedChangeListener((button,value)->{
            if(!rendering) repository.setSnapEnabled(value);
        });
        opacitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
                if (fromUser && !rendering) repository.setOpacity(50+progress);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        findViewById(R.id.overlay_reset_all_button).setOnClickListener(v->confirmReset());
        findViewById(R.id.overlay_settings_back).setOnClickListener(v->finish());
        render(repository.load());
    }
    @Override protected void onStart() {
        super.onStart();
        repository.addListener(listener);
        render(repository.load());
    }
    @Override protected void onStop() {
        repository.removeListener(listener);
        super.onStop();
    }
    private void render(OverlaySettings s) {
        rendering=true;
        try {
            snapSwitch.setChecked(s.snapEnabled);
            opacitySeek.setProgress(s.opacityPercent-50);
            opacityLabel.setText(getString(R.string.overlay_opacity_format,s.opacityPercent));
        } finally { rendering=false; }
    }
    private void confirmReset() {
        new AlertDialog.Builder(this).setTitle(R.string.overlay_reset_title)
                .setMessage(R.string.overlay_reset_message)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.overlay_reset_confirm,(dialog,which)->repository.resetAll())
                .show();
    }
}
