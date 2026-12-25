package com.example.floatingcontrolmanager.util;

/** 途中のRuntimeExceptionで以降の解放をスキップしない。呼出側で再試行を制御。 */
public final class CleanupTasks {
    private CleanupTasks() {}
    public static void runAll(Runnable... tasks) {
        RuntimeException first = null;
        for (Runnable task : tasks) {
            try { task.run(); }
            catch (RuntimeException ex) {
                if (first == null) first = ex;
                else if (first != ex) first.addSuppressed(ex);
            }
        }
        if (first != null) throw first;
    }
}
