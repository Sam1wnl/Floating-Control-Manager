package com.example.floatingcontrolmanager.util;

import org.junit.Test;
import static org.junit.Assert.*;

public final class CleanupTasksTest {
    @Test public void executesAllTasksInOrder() {
        StringBuilder order = new StringBuilder();
        CleanupTasks.runAll(() -> order.append(1), () -> order.append(2), () -> order.append(3));
        assertEquals("123", order.toString());
    }
    @Test public void exceptionsDoNotSkipLaterTasks() {
        StringBuilder order = new StringBuilder();
        RuntimeException first = new IllegalStateException("first");
        RuntimeException second = new IllegalArgumentException("second");
        try {
            CleanupTasks.runAll(() -> { order.append(1); throw first; },
                    () -> { order.append(2); throw second; }, () -> order.append(3));
            throw new AssertionError("Expected exception");
        } catch (RuntimeException ex) {
            assertTrue(ex == first);
            assertEquals(1, ex.getSuppressed().length);
            assertTrue(ex.getSuppressed()[0] == second);
        }
        assertEquals("123", order.toString());
    }
    @Test public void sharedExceptionDoesNotCauseSelfSuppression() {
        RuntimeException failure = new IllegalStateException();
        int[] count = {0};
        try {
            CleanupTasks.runAll(() -> { throw failure; }, () -> { throw failure; }, () -> count[0]++);
            throw new AssertionError("Expected exception");
        } catch (RuntimeException ex) { assertTrue(ex == failure); }
        assertEquals(1, count[0]);
    }
}
