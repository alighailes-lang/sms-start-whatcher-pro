package com.example.smsreceiver;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class WifiTriggerActivity extends Activity {

    private static final String TAG = "WifiTriggerActivity";
    private static final long DEBOUNCE_MS = 4500L;
    private static final long STEP_GAP_MS = 3000L;
    private static volatile long lastTriggerElapsedMs = -DEBOUNCE_MS;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Runnable> scheduledRunnables = new ArrayList<>();
    private SharedPreferences prefs;

    private static class CustomActionItem {
        String type;
        boolean enabled;
        String cond;
        float x1, y1, x2, y2;
        int repeat;
        long delay;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        long now = SystemClock.elapsedRealtime();
        if (now - lastTriggerElapsedMs < DEBOUNCE_MS) {
            finish();
            return;
        }
        lastTriggerElapsedMs = now;

        applyLockScreenFlags();

        prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE);
        ShizukuHelper.ensureAvailable(this, 2500L);
        long unlockOffsetMs = runAutoPatternUnlockIfConfigured();
        String rawCmd = getIntent() != null ? getIntent().getStringExtra(SmsReceiver.EXTRA_SMS_COMMAND) : null;
        final String command = (rawCmd == null || rawCmd.trim().isEmpty())
                ? "START"
                : rawCmd.trim().toUpperCase();

        boolean use3sGap = prefs.getBoolean("use_3s_gap", false);
        Log.i(TAG, "Trigger started: command=" + command + ", use3sGap=" + use3sGap
                + ", unlockOffsetMs=" + unlockOffsetMs);
        List<Runnable> tasks = buildTaskList(command);

        if (tasks.isEmpty()) {
            scheduleFinish(unlockOffsetMs + 1500L);
            return;
        }

        if (use3sGap) {
            long cursor = unlockOffsetMs + 400L;
            for (Runnable task : tasks) {
                postTracked(task, cursor);
                cursor += STEP_GAP_MS;
            }
            scheduleFinish(cursor + 800L);
        } else {
            long maxDelay = unlockOffsetMs + 500L;
            for (ScheduledTask st : buildCustomDelayTasks(command)) {
                long d = unlockOffsetMs + Math.max(0L, st.delayMs);
                postTracked(st.runnable, d);
                if (d > maxDelay) maxDelay = d;
            }
            scheduleFinish(maxDelay + 1500L);
        }
    }

    private static class ScheduledTask {
        final long delayMs;
        final Runnable runnable;

        ScheduledTask(long delayMs, Runnable runnable) {
            this.delayMs = delayMs;
            this.runnable = runnable;
        }
    }

    private List<ScheduledTask> buildCustomDelayTasks(String command) {
        List<ScheduledTask> list = new ArrayList<>();
        boolean runAll = "START".equals(command);

        if ((runAll || "DATA".equals(command)) && prefs.getBoolean("en_data", true)) {
            list.add(new ScheduledTask(Math.max(0L, prefs.getLong("data_delay", 0L)), this::runMobileDataTask));
        }
        if ((runAll || "WIFI".equals(command)) && prefs.getBoolean("en_wifi", true)) {
            list.add(new ScheduledTask(Math.max(0L, prefs.getLong("wifi_delay", 0L)), this::runWifiTask));
        }
        if ((runAll || "BT".equals(command)) && prefs.getBoolean("en_bt", true)) {
            list.add(new ScheduledTask(Math.max(0L, prefs.getLong("bt_delay", 0L)), this::runBluetoothTask));
        }
        if ((runAll || "LOC".equals(command)) && prefs.getBoolean("en_loc", true)) {
            list.add(new ScheduledTask(Math.max(0L, prefs.getLong("loc_delay", 0L)), this::runLocationTask));
        }

        for (CustomActionItem item : loadCustomActions()) {
            if (!item.enabled) continue;
            list.add(new ScheduledTask(item.delay, () -> executeCustomAction(item)));
        }

        if (prefs.getBoolean("en_app", true)) {
            list.add(new ScheduledTask(Math.max(0L, prefs.getLong("app_delay", 0L)), this::runTargetAppTask));
        }
        return list;
    }

    private List<Runnable> buildTaskList(String command) {
        List<Runnable> list = new ArrayList<>();
        boolean runAll = "START".equals(command);

        if ((runAll || "DATA".equals(command)) && prefs.getBoolean("en_data", true)) {
            list.add(this::runMobileDataTask);
        }
        if ((runAll || "WIFI".equals(command)) && prefs.getBoolean("en_wifi", true)) {
            list.add(this::runWifiTask);
        }
        if ((runAll || "BT".equals(command)) && prefs.getBoolean("en_bt", true)) {
            list.add(this::runBluetoothTask);
        }
        if ((runAll || "LOC".equals(command)) && prefs.getBoolean("en_loc", true)) {
            list.add(this::runLocationTask);
        }

        for (CustomActionItem item : loadCustomActions()) {
            if (!item.enabled) continue;
            list.add(() -> executeCustomAction(item));
        }

        if (prefs.getBoolean("en_app", true)) {
            list.add(this::runTargetAppTask);
        }
        return list;
    }

    private long runAutoPatternUnlockIfConfigured() {
        String seq = prefs.getString("unlock_pattern", "").trim();
        if (seq.isEmpty()) return 0L;
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardLocked()) return 0L;

        final float[] grid = getPatternGridCoords();
        final float unlockX = grid[1];
        final float h = Math.max(1f, getResources().getDisplayMetrics().heightPixels);
        final float swipeStartY = h * (2800f / 3200f);
        final float swipeEndY = h * (1300f / 3200f);
        postTracked(() -> swipe(unlockX, swipeStartY, unlockX, swipeEndY, 300L), 350L);
        long unlockOffsetMs = 350L + 300L;

        String[] parts = seq.split("[^1-9]+");
        List<float[]> pts = new ArrayList<>();
        for (String pt : parts) {
            if (!pt.isEmpty()) {
                float[] xy = getPatternDotCoords(pt.charAt(0));
                if (xy != null) pts.add(xy);
            }
        }
        if (pts.size() < 2) return unlockOffsetMs;

        long cursor = 1050L;
        for (int idx = 0; idx < pts.size() - 1; idx++) {
            final float[] a = pts.get(idx);
            final float[] b = pts.get(idx + 1);
            postTracked(() -> swipe(a[0], a[1], b[0], b[1], 240L), cursor);
            cursor += 260L;
        }
        return Math.max(unlockOffsetMs, cursor);
    }

    private float getPatternCoord(String key, float fallback) {
        try {
            float value = prefs.getFloat(key, fallback);
            return value >= 0f ? value : fallback;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private float[] getPatternGridCoords() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float w = Math.max(1f, dm.widthPixels);
        float h = Math.max(1f, dm.heightPixels);
        float xL = getPatternCoord("pattern_xL", w * (360f / 1440f));
        float xC = getPatternCoord("pattern_xC", w * (825f / 1440f));
        float xR = getPatternCoord("pattern_xR", w * (1290f / 1440f));
        float yT = getPatternCoord("pattern_yT", h * (2120f / 3200f));
        float yM = getPatternCoord("pattern_yM", h * (2585f / 3200f));
        float yB = getPatternCoord("pattern_yB", h * (3050f / 3200f));
        return new float[]{xL, xC, xR, yT, yM, yB};
    }

    private float[] getPatternDotCoords(char dot) {
        float[] grid = getPatternGridCoords();
        float xL = grid[0], xC = grid[1], xR = grid[2];
        float yT = grid[3], yM = grid[4], yB = grid[5];
        switch (dot) {
            case '1': return new float[]{xL, yT};
            case '2': return new float[]{xC, yT};
            case '3': return new float[]{xR, yT};
            case '4': return new float[]{xL, yM};
            case '5': return new float[]{xC, yM};
            case '6': return new float[]{xR, yM};
            case '7': return new float[]{xL, yB};
            case '8': return new float[]{xC, yB};
            case '9': return new float[]{xR, yB};
            default: return null;
        }
    }

    private void applyLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) {
                km.requestDismissKeyguard(this, null);
            }
        }
    }

    private void postTracked(Runnable r, long delayMs) {
        Runnable wrapper = () -> {
            if (!isFinishing() && !isDestroyed()) {
                r.run();
            }
        };
        scheduledRunnables.add(wrapper);
        handler.postDelayed(wrapper, delayMs);
    }

    private void scheduleFinish(long delayMs) {
        handler.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                finish();
            }
        }, delayMs);
    }

    private boolean isMobileDataEnabled() {
        int val = Settings.Global.getInt(getContentResolver(), "mobile_data", 0);
        return val == 1;
    }

    private void runMobileDataTask() {
        if (isMobileDataEnabled()) return;

        if (SecureSettingsHelper.setMobileDataEnabled(this, true)) return;

        Log.i(TAG, "Mobile data: direct enable failed, falling back to accessibility panel taps");
        openInternetPanel();
        float x1 = prefs.getFloat("data_tap_x", -1f);
        float y1 = prefs.getFloat("data_tap_y", -1f);
        float x2 = prefs.getFloat("data_tap_x2", -1f);
        float y2 = prefs.getFloat("data_tap_y2", -1f);

        if (x1 >= 0f && y1 >= 0f) {
            postTracked(() -> {
                if (!isMobileDataEnabled()) tap(x1, y1);
            }, 550L);
        }
        if (x2 >= 0f && y2 >= 0f) {
            postTracked(() -> {
                if (!isMobileDataEnabled()) tap(x2, y2);
            }, 1150L);
        }
    }

    private boolean isWifiEnabled() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return wm != null && wm.isWifiEnabled();
    }

    private void runWifiTask() {
        if (isWifiEnabled()) return;

        if (SecureSettingsHelper.setWifiEnabled(this, true)) return;

        Log.i(TAG, "Wi-Fi: direct enable failed, falling back to accessibility panel taps");
        float x1 = prefs.getFloat("tap_x", -1f);
        float y1 = prefs.getFloat("tap_y", -1f);
        float x2 = prefs.getFloat("tap_x2", -1f);
        float y2 = prefs.getFloat("tap_y2", -1f);

        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                wm.setWifiEnabled(true);
            } catch (SecurityException ignored) {
            }
        }

        if (isWifiEnabled()) return;

        openInternetPanel();
        if (x1 >= 0f && y1 >= 0f) {
            postTracked(() -> {
                if (!isWifiEnabled()) tap(x1, y1);
            }, 550L);
        }
        if (x2 >= 0f && y2 >= 0f) {
            postTracked(() -> {
                if (!isWifiEnabled()) tap(x2, y2);
            }, 1150L);
        }
    }

    private BluetoothAdapter getBluetoothAdapter() {
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        return bm != null ? bm.getAdapter() : BluetoothAdapter.getDefaultAdapter();
    }

    private boolean isBluetoothEnabled() {
        BluetoothAdapter adapter = getBluetoothAdapter();
        return adapter != null && adapter.isEnabled();
    }

    private void runBluetoothTask() {
        if (isBluetoothEnabled()) return;

        if (SecureSettingsHelper.setBluetoothEnabled(this, true)) return;

        BluetoothAdapter adapter = getBluetoothAdapter();
        if (adapter != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                adapter.enable();
            } catch (SecurityException ignored) {
            }
        }

        if (isBluetoothEnabled()) return;

        Log.i(TAG, "Bluetooth: direct enable failed, falling back to accessibility");
        safeStartActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        float x1 = prefs.getFloat("bt_tap_x", -1f);
        float y1 = prefs.getFloat("bt_tap_y", -1f);
        float x2 = prefs.getFloat("bt_tap_x2", -1f);
        float y2 = prefs.getFloat("bt_tap_y2", -1f);

        if (x1 >= 0f && y1 >= 0f) {
            postTracked(() -> {
                if (!isBluetoothEnabled()) tap(x1, y1);
            }, 650L);
        }
        if (x2 >= 0f && y2 >= 0f) {
            postTracked(() -> {
                if (!isBluetoothEnabled()) tap(x2, y2);
            }, 1300L);
        }
    }

    private boolean isLocationEnabled() {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return lm.isLocationEnabled();
        }
        boolean gps = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean net = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        return gps || net;
    }

    private void runLocationTask() {
        if (isLocationEnabled()) return;

        if (SecureSettingsHelper.setLocationEnabled(this, true)) return;

        safeStartActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        float x = prefs.getFloat("loc_tap_x", -1f);
        float y = prefs.getFloat("loc_tap_y", -1f);

        if (x >= 0f && y >= 0f) {
            postTracked(() -> {
                if (!isLocationEnabled()) tap(x, y);
            }, 700L);
        }
    }

    private void runTargetAppTask() {
        String pkg = prefs.getString("target_app_pkg", "");
        if (pkg == null || pkg.trim().isEmpty()) return;
        pkg = pkg.trim();

        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            safeStartActivity(launchIntent);
        } else {
            Intent marketIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg));
            marketIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            safeStartActivity(marketIntent);
        }
    }

    private void openInternetPanel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            safeStartActivity(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY));
        } else {
            safeStartActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
        }
    }

    private void safeStartActivity(Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void tap(float x, float y) {
        WifiClickService svc = WifiClickService.instance;
        if (svc != null && x >= 0f && y >= 0f) {
            svc.tapAt(x, y);
        }
    }

    private void swipe(float x1, float y1, float x2, float y2, long durationMs) {
        WifiClickService svc = WifiClickService.instance;
        if (svc != null && x1 >= 0f && y1 >= 0f && x2 >= 0f && y2 >= 0f) {
            svc.swipeAt(x1, y1, x2, y2, durationMs);
        }
    }

    private boolean evaluateCondition(String cond) {
        if (cond == null || "always".equals(cond)) return true;

        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        int ringer = am != null ? am.getRingerMode() : AudioManager.RINGER_MODE_NORMAL;

        switch (cond) {
            case "ringer_silent":
                return ringer == AudioManager.RINGER_MODE_SILENT;
            case "ringer_vibrate":
                return ringer == AudioManager.RINGER_MODE_VIBRATE;
            case "ringer_normal":
                return ringer == AudioManager.RINGER_MODE_NORMAL;
            case "bt_on":
                return isBluetoothEnabled();
            case "bt_off":
                return !isBluetoothEnabled();
            case "wifi_on":
                return isWifiEnabled();
            case "wifi_off":
                return !isWifiEnabled();
            case "data_on":
                return isMobileDataEnabled();
            case "data_off":
                return !isMobileDataEnabled();
            case "loc_on":
                return isLocationEnabled();
            case "loc_off":
                return !isLocationEnabled();
            default:
                return true;
        }
    }

    private void executeCustomAction(CustomActionItem item) {
        if (!item.enabled || !evaluateCondition(item.cond)) return;
        int count = Math.max(1, Math.min(20, item.repeat));
        for (int i = 0; i < count; i++) {
            long stepOffset = i * 260L;
            postTracked(() -> {
                if ("swipe".equalsIgnoreCase(item.type)) {
                    swipe(item.x1, item.y1, item.x2, item.y2, 350L);
                } else {
                    tap(item.x1, item.y1);
                }
            }, stepOffset);
        }
    }

    private List<CustomActionItem> loadCustomActions() {
        List<CustomActionItem> items = new ArrayList<>();
        String jsonStr = prefs.getString("custom_actions_json", "[]");
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                CustomActionItem item = new CustomActionItem();
                item.type = obj.optString("type", "tap");
                item.enabled = obj.optBoolean("enabled", true);
                item.cond = obj.optString("cond", "always");
                item.x1 = (float) obj.optDouble("x1", -1.0);
                item.y1 = (float) obj.optDouble("y1", -1.0);
                item.x2 = (float) obj.optDouble("x2", -1.0);
                item.y2 = (float) obj.optDouble("y2", -1.0);
                item.repeat = Math.max(1, Math.min(20, obj.optInt("repeat", 1)));
                item.delay = Math.max(0L, obj.optLong("delay", 0L));
                items.add(item);
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    @Override
    protected void onDestroy() {
        for (Runnable r : scheduledRunnables) {
            handler.removeCallbacks(r);
        }
        scheduledRunnables.clear();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
