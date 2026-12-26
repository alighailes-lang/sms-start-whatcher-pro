package com.example.smsreceiver;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

public class CoordinateCaptureActivity extends Activity {

    public static final String EXTRA_TARGET = "target";
    public static final String EXTRA_CAPTURED_X = "captured_x";
    public static final String EXTRA_CAPTURED_Y = "captured_y";

    private WindowManager windowManager;
    private View overlayView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final String target = getIntent().getStringExtra(EXTRA_TARGET) != null
                ? getIntent().getStringExtra(EXTRA_TARGET).toLowerCase()
                : "wifi";

        if (Settings.canDrawOverlays(this)) {
            windowManager = (WindowManager) getApplicationContext().getSystemService(WINDOW_SERVICE);
            if (windowManager != null) {
                launchTargetSystemScreen(target);
                showOverlay(target);
            } else {
                showOverlayUnavailableFallback(target);
            }
        } else {
            showOverlayUnavailableFallback(target);
        }
    }

    private void showOverlayUnavailableFallback(String target) {
        Toast.makeText(this, "Grant Display Over Other Apps to pick over settings", Toast.LENGTH_LONG).show();
        showFallback(target);
    }

    private void launchTargetSystemScreen(String target) {
        Intent intent;
        switch (target) {
            case "bt":
                intent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                break;
            case "loc":
                intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
                break;
            case "data":
            case "data2":
            case "wifi":
            case "wifi2":
            default:
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    intent = new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY);
                } else {
                    intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
                }
                break;
        }
        try {
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void showOverlay(final String target) {
        FrameLayout root = buildCaptureView(target, true);
        root.setClickable(true);
        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                float x = Math.round(event.getRawX());
                float y = Math.round(event.getRawY());
                finishCapture(target, x, y);
                return true;
            }
            return false;
        });

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;

        try {
            windowManager.addView(root, params);
            overlayView = root;
        } catch (Exception e) {
            showOverlayUnavailableFallback(target);
        }
    }

    private void showFallback(final String target) {
        FrameLayout root = buildCaptureView(target, false);
        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                float x = Math.round(event.getX());
                float y = Math.round(event.getY());
                finishCapture(target, x, y);
                return true;
            }
            return false;
        });
        setContentView(root);
    }

    private FrameLayout buildCaptureView(String target, boolean transparent) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(transparent ? Color.TRANSPARENT : Color.argb(145, 7, 15, 28));

        TextView banner = new TextView(this);
        banner.setText("Tap screen to capture [" + target.toUpperCase() + "] X, Y");
        banner.setTextColor(Color.WHITE);
        banner.setTextSize(16f);
        banner.setTypeface(Typeface.DEFAULT_BOLD);
        banner.setGravity(Gravity.CENTER);
        banner.setPadding(36, 28, 36, 28);
        banner.setBackgroundColor(Color.parseColor("#0F1E33"));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        params.topMargin = 140;
        root.addView(banner, params);
        return root;
    }

    private void finishCapture(String target, float x, float y) {
        saveTargetCoordinates(target, x, y);
        removeOverlay();
        Toast.makeText(
                getApplicationContext(),
                "Saved " + target.toUpperCase() + ": (" + (int) x + ", " + (int) y + ")",
                Toast.LENGTH_SHORT
        ).show();

        Intent result = new Intent();
        result.putExtra(EXTRA_TARGET, target);
        result.putExtra(EXTRA_CAPTURED_X, x);
        result.putExtra(EXTRA_CAPTURED_Y, y);
        setResult(RESULT_OK, result);
        finish();
    }

    private void removeOverlay() {
        if (overlayView != null && windowManager != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Exception ignored) {
            }
        }
        overlayView = null;
    }

    @Override
    protected void onDestroy() {
        removeOverlay();
        super.onDestroy();
    }

    private void saveTargetCoordinates(String target, float x, float y) {
        SharedPreferences prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        switch (target) {
            case "data":
                editor.putFloat("data_tap_x", x);
                editor.putFloat("data_tap_y", y);
                break;
            case "data2":
                editor.putFloat("data_tap_x2", x);
                editor.putFloat("data_tap_y2", y);
                break;
            case "bt":
                editor.putFloat("bt_tap_x", x);
                editor.putFloat("bt_tap_y", y);
                break;
            case "loc":
                editor.putFloat("loc_tap_x", x);
                editor.putFloat("loc_tap_y", y);
                break;
            case "wifi2":
                editor.putFloat("tap_x2", x);
                editor.putFloat("tap_y2", y);
                break;
            case "wifi":
            default:
                editor.putFloat("tap_x", x);
                editor.putFloat("tap_y", y);
                break;
        }
        editor.apply();
    }
}
