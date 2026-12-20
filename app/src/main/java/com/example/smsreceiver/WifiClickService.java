package com.example.smsreceiver;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

public class WifiClickService extends AccessibilityService {

    public static volatile WifiClickService instance;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // No-op; gesture execution is driven directly via tapAt/swipeAt.
    }

    @Override
    public void onInterrupt() {
        // No-op.
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    public boolean tapAt(float x, float y) {
        if (x < 0 || y < 0) return false;
        Path path = new Path();
        path.moveTo(x, y);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0L, 60L);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();

        return dispatchOnMain(gesture);
    }

    public boolean swipeAt(float x1, float y1, float x2, float y2, long durationMs) {
        if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0) return false;
        long clampedDuration = Math.max(100L, Math.min(3000L, durationMs));

        Path path = new Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0L, clampedDuration);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();

        return dispatchOnMain(gesture);
    }

    private boolean dispatchOnMain(GestureDescription gesture) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return dispatchGesture(gesture, null, null);
        }
        final boolean[] dispatched = {false};
        final Object lock = new Object();
        mainHandler.post(() -> {
            synchronized (lock) {
                dispatched[0] = dispatchGesture(gesture, null, null);
                lock.notify();
            }
        });
        synchronized (lock) {
            try {
                lock.wait(1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return dispatched[0];
    }
}