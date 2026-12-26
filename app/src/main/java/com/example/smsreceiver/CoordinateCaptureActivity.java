package com.example.smsreceiver;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

public class CoordinateCaptureActivity extends Activity {

    public static final String EXTRA_TARGET = "target";
    public static final String EXTRA_CAPTURED_X = "captured_x";
    public static final String EXTRA_CAPTURED_Y = "captured_y";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final String target = getIntent().getStringExtra(EXTRA_TARGET) != null
                ? getIntent().getStringExtra(EXTRA_TARGET).toLowerCase()
                : "wifi";

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.argb(145, 7, 15, 28));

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

        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    float x = Math.round(event.getX());
                    float y = Math.round(event.getY());
                    saveTargetCoordinates(target, x, y);
                    Toast.makeText(
                            CoordinateCaptureActivity.this,
                            "Saved " + target.toUpperCase() + ": (" + (int) x + ", " + (int) y + ")",
                            Toast.LENGTH_SHORT
                    ).show();

                    Intent result = new Intent();
                    result.putExtra(EXTRA_TARGET, target);
                    result.putExtra(EXTRA_CAPTURED_X, x);
                    result.putExtra(EXTRA_CAPTURED_Y, y);
                    setResult(RESULT_OK, result);
                    finish();
                    return true;
                }
                return false;
            }
        });

        setContentView(root);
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
            case "bt2":
                editor.putFloat("bt_tap_x2", x);
                editor.putFloat("bt_tap_y2", y);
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