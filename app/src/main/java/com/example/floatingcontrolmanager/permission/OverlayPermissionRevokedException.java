package com.example.floatingcontrolmanager.permission;

/** Window操作直前に権限が確認できなかった場合の識別用例外。 */
public final class OverlayPermissionRevokedException extends SecurityException {
    public OverlayPermissionRevokedException() {
        super("Overlay permission is not granted");
    }
}
