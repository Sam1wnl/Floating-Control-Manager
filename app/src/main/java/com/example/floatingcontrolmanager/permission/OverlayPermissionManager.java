package com.example.floatingcontrolmanager.permission;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/**
 * オーバーレイ権限の照会と設定画面への遷移用Intentを担当する。
 * ActivityやViewは保持しない。
 */
public final class OverlayPermissionManager {

    private final Context appContext;

    public OverlayPermissionManager(Context context) {
        appContext = context.getApplicationContext();
    }

    public boolean isGranted() {
        return Settings.canDrawOverlays(appContext);
    }

    public Intent createPermissionSettingsIntent() {
        // 対象のAndroid 12〜16では、アプリ一覧から利用者が対象を選択する。
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
    }
}
