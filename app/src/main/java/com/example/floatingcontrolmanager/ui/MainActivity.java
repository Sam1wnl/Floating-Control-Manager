package com.example.floatingcontrolmanager.ui;

import android.content.ActivityNotFoundException;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private OverlayPermissionManager permissionManager;
    private TextView permissionStatusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main),
                (view, insets) -> {
                    Insets safeArea = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                                    | WindowInsetsCompat.Type.displayCutout());
                    view.setPadding(safeArea.left, safeArea.top,
                            safeArea.right, safeArea.bottom);
                    return insets;
                });

        permissionManager = new OverlayPermissionManager(this);
        permissionStatusText = findViewById(R.id.permission_status_text);

        findViewById(R.id.permission_settings_button)
                .setOnClickListener(view -> openOverlayPermissionSettings());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionStatus();
    }

    private void refreshPermissionStatus() {
        boolean granted = permissionManager.isGranted();
        permissionStatusText.setText(granted
                ? R.string.overlay_permission_granted
                : R.string.overlay_permission_denied);
    }

    private void openOverlayPermissionSettings() {
        try {
            startActivity(permissionManager.createPermissionSettingsIntent());
        } catch (ActivityNotFoundException | SecurityException exception) {
            Log.w(TAG, "Unable to open overlay permission settings", exception);
            Toast.makeText(this,
                    R.string.overlay_permission_settings_error,
                    Toast.LENGTH_LONG).show();
        }
    }
}
