package com.example.floatingcontrolmanager.overlay;

import android.content.Context;
import android.view.LayoutInflater;
import android.widget.FrameLayout;

import com.example.floatingcontrolmanager.R;

/** 表示専用。ジェスチャー処理は次のコミットで追加する。 */
public final class FloatingOverlayView extends FrameLayout {
    public FloatingOverlayView(Context context) {
        super(context);
        LayoutInflater.from(context).inflate(R.layout.view_floating_overlay, this, true);
    }
}
