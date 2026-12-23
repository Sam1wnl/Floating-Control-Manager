package com.example.floatingcontrolmanager.ui;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.floatingcontrolmanager.FloatingControlApplication;
import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.data.RuntimeStateStore;
import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.ServiceStatus;
import com.example.floatingcontrolmanager.model.StopReason;
import com.example.floatingcontrolmanager.permission.OverlayPermissionManager;
import com.example.floatingcontrolmanager.service.OverlayServiceClient;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";

    private OverlayPermissionManager permissionManager;
    private RuntimeStateStore store;
    private OverlayServiceClient client;
    private TextView permissionStatusText;
    private TextView serviceStatusText;
    private TextView notificationStatusText;
    private Button startButton;
    private Button stopButton;
    private Button notificationButton;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> refreshNotificationStatus());

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets safeArea = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });

        permissionManager = new OverlayPermissionManager(this);
        store = ((FloatingControlApplication) getApplication()).getRuntimeStateStore();
        client = new OverlayServiceClient(this, store);
        permissionStatusText = findViewById(R.id.permission_status_text);
        serviceStatusText = findViewById(R.id.service_status_text);
        notificationStatusText = findViewById(R.id.notification_status_text);
        startButton = findViewById(R.id.service_start_button);
        stopButton = findViewById(R.id.service_stop_button);
        notificationButton = findViewById(R.id.notification_permission_button);

        findViewById(R.id.permission_settings_button)
                .setOnClickListener(v -> openOverlayPermissionSettings());
        findViewById(R.id.overlay_settings_button).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        startButton.setOnClickListener(v -> onStartClicked());
        stopButton.setOnClickListener(v -> onStopClicked());
        notificationButton.setOnClickListener(v -> requestNotificationPermission());

        // Activityのライフサイクルに従う購読。Activity再生成時も最新値を受け取る。
        store.observeState().observe(this, this::render);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshPermissionStatus();
        refreshNotificationStatus();
        render(store.current());
    }

    private void onStartClicked() {
        if (!permissionManager.isGranted()) {
            openOverlayPermissionSettings();
            return;
        }
        if (!client.startFromForeground(this)) {
            Toast.makeText(this, R.string.service_start_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void onStopClicked() {
        if (!client.requestStop(this)) {
            Toast.makeText(this, R.string.service_stop_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void render(RuntimeSnapshot snapshot) {
        int message;
        switch (snapshot.status) {
            case STARTING: message = R.string.service_status_starting; break;
            case RUNNING: message = R.string.service_status_running; break;
            case STOPPING: message = R.string.service_status_stopping; break;
            default:
                if (snapshot.lastStopReason == StopReason.START_FAILED) {
                    message = R.string.service_status_failed;
                } else if (snapshot.lastStopReason == StopReason.PERMISSION_REVOKED) {
                    message = R.string.service_status_permission_lost;
                } else if (snapshot.lastStopReason == StopReason.WINDOW_FAILED) {
                    message = R.string.service_status_window_failed;
                } else {
                    message = R.string.service_status_stopped;
                }
        }
        if (snapshot.status == ServiceStatus.RUNNING) {
            int stateLabel;
            switch (snapshot.overlayState) {
                case COLLAPSED: stateLabel = R.string.overlay_state_collapsed; break;
                case EXPANDED: stateLabel = R.string.overlay_state_expanded; break;
                case EDITING: stateLabel = R.string.overlay_state_editing; break;
                default: stateLabel = R.string.overlay_state_hidden;
            }
            serviceStatusText.setText(getString(R.string.overlay_running_detail,
                    getString(stateLabel), snapshot.operationCount));
        } else {
            serviceStatusText.setText(message);
        }
        startButton.setEnabled(snapshot.status == ServiceStatus.STOPPED);
        stopButton.setEnabled(snapshot.status == ServiceStatus.RUNNING);
        refreshPermissionStatus();
    }

    private void refreshPermissionStatus() {
        permissionStatusText.setText(permissionManager.isGranted()
                ? R.string.overlay_permission_granted : R.string.overlay_permission_denied);
    }

    private void openOverlayPermissionSettings() {
        try {
            startActivity(permissionManager.createPermissionSettingsIntent());
        } catch (ActivityNotFoundException | SecurityException exception) {
            Log.w(TAG, "Unable to open overlay permission settings", exception);
            Toast.makeText(this, R.string.overlay_permission_settings_error, Toast.LENGTH_LONG).show();
        }
    }

    private void refreshNotificationStatus() {
        if (Build.VERSION.SDK_INT < 33) {
            notificationButton.setVisibility(View.GONE);
            notificationStatusText.setText(R.string.notification_permission_not_required);
            return;
        }
        boolean granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        notificationStatusText.setText(granted ? R.string.notification_permission_granted
                : R.string.notification_permission_denied);
        notificationButton.setVisibility(granted ? View.GONE : View.VISIBLE);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }
}
