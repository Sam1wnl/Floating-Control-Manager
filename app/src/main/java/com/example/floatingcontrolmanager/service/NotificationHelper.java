package com.example.floatingcontrolmanager.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.floatingcontrolmanager.R;
import com.example.floatingcontrolmanager.ui.MainActivity;
import com.example.floatingcontrolmanager.util.CleanupTasks;

public final class NotificationHelper {
    public static final int NOTIFICATION_ID = 1001;
    private static final String CHANNEL_ID = "floating_control_service";

    private final Context context;
    private final NotificationManager manager;
    private PendingIntent stopPending;

    public NotificationHelper(Context context) {
        this.context = context.getApplicationContext();
        manager = this.context.getSystemService(NotificationManager.class);
    }

    public void ensureChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.service_channel_name), NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(context.getString(R.string.service_channel_description));
        manager.createNotificationChannel(channel);
    }

    public Notification buildRunningNotification(long sessionId) {
        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPending = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        // data URIも識別子にすることで、以前のセッションの停止通知と混同しない。
        Intent stop = new Intent(context, FloatingOverlayService.class)
                .setAction(FloatingOverlayService.ACTION_STOP_NOTIFICATION)
                .setData(Uri.parse("floatingcontrolmanager://stop/" + sessionId))
                .putExtra(FloatingOverlayService.EXTRA_SESSION_ID, sessionId);
        stopPending = PendingIntent.getService(context, 0, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_floating_notification)
                .setContentTitle(context.getString(R.string.service_notification_title))
                .setContentText(context.getString(R.string.service_notification_text))
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_floating_notification),
                        context.getString(R.string.service_stop), stopPending).build())
                .build();
    }

    public void cancel() {
        CleanupTasks.runAll(
                () -> {
                    if (stopPending != null) stopPending.cancel();
                    stopPending = null;
                },
                () -> manager.cancel(NOTIFICATION_ID));
    }
}
