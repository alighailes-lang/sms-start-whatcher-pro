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
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class WifiTriggerActivity extends Activity {

    public static final String DEFAULT_CUSTOM_ACTIONS_JSON = "["
            + "{\"type\":\"tap\",\"enabled\":true,\"cond\":\"always\",\"x1\":1175,\"y1\":2175,\"x2\":0,\"y2\":0,\"repeat\":1,\"delay\":4000},"
            + "{\"type\":\"tap\",\"enabled\":true,\"cond\":\"always\",\"x1\":800,\"y1\":2280,\"x2\":0,\"y2\":0,\"repeat\":1,\"delay\":10000},"
            + "{\"type\":\"tap\",\"enabled\":true,\"cond\":\"always\",\"x1\":1400,\"y1\":2150,\"x2\":0,\"y2\":0,\"repeat\":1,\"delay\":13000},"
            + "{\"type\":\"tap\",\"enabled\":true,\"cond\":\"always\",\"x1\":1400,\"y1\":2150,\"x2\":0,\"y2\":0,\"repeat\":1,\"delay\":20000},"
            + "{\"type\":\"tap\",\"enabled\":true,\"cond\":\"always\",\"x1\":1400,\"y1\":2150,\"x2\":0,\"y2\":0,\"repeat\":1,\"delay\":21000}"
            + "]";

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
        String rawCmd = getIntent() != null ? getIntent().getStringExtra(SmsReceiver.EXTRA_SMS_COMMAND) : null;
        final String command = (rawCmd == null || rawCmd.trim().isEmpty())
                ? "START"
                : rawCmd.trim().toUpperCase();

        boolean use3sGap = prefs.getBoolean("use_3s_gap", false);
        List<Runnable> tasks = buildTaskList(command);

        if (tasks.isEmpty()) {
            scheduleFinish(1500L);
            return;
        }

        if (use3sGap) {
            long cursor = 400L;
            for (Runnable task : tasks) {
                postTracked(task, cursor);
                cursor += STEP_GAP_MS;
            }
            scheduleFinish(cursor + 800L);
        } else {
            long maxDelay = 500L;
            for (ScheduledTask st : buildCustomDelayTasks(command)) {
                long d = Math.max(0L, st.delayMs);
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
            list.add(new ScheduledTask(prefs.getLong("data_delay", 3000L), this::runMobileDataTask));
        }
        if ((runAll || "WIFI".equals(command)) && prefs.getBoolean("en_wifi", true)) {
            list.add(new ScheduledTask(prefs.getLong("wifi_delay", 6000L), this::runWifiTask));
        }
        if ((runAll || "BT".equals(command)) && prefs.getBoolean("en_bt", true)) {
            list.add(new ScheduledTask(prefs.getLong("bt_delay", 12000L), this::runBluetoothTask));
        }
        if ((runAll || "LOC".equals(command)) && prefs.getBoolean("en_loc", true)) {
            list.add(new ScheduledTask(prefs.getLong("loc_delay", 15000L), this::runLocationTask));
        }

        for (CustomActionItem item : loadCustomActions()) {
            if (!item.enabled) continue;
            list.add(new ScheduledTask(item.delay, () -> executeCustomAction(item)));
        }

        if (prefs.getBoolean("en_app", true)) {
            list.add(new ScheduledTask(prefs.getLong("app_delay", 18000L), this::runTargetAppTask));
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

        openInternetPanel();
        float x1 = prefs.getFloat("data_tap_x", 1175f);
        float y1 = prefs.getFloat("data_tap_y", 2275f);
        float x2 = prefs.getFloat("data_tap_x2", 1175f);
        float y2 = prefs.getFloat("data_tap_y2", 2775f);

        postTracked(() -> {
            if (!isMobileDataEnabled()) tap(x1, y1);
        }, 550L);

        postTracked(() -> {
            if (!isMobileDataEnabled()) tap(x2, y2);
        }, 1150L);

        postTracked(() -> {
            if (!isMobileDataEnabled()) tap(x1, y1);
        }, 1750L);
    }

    private boolean isWifiEnabled() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return wm != null && wm.isWifiEnabled();
    }

    private void runWifiTask() {
        if (isWifiEnabled()) return;

        float x1 = prefs.getFloat("tap_x", 1175f);
        float y1 = prefs.getFloat("tap_y", 2500f);
        float x2 = prefs.getFloat("tap_x2", 1175f);
        float y2 = prefs.getFloat("tap_y2", 2875f);

        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                wm.setWifiEnabled(true);
            } catch (SecurityException ignored) {
            }
        }

        if (isWifiEnabled()) return;

        openInternetPanel();
        postTracked(() -> {
            if (!isWifiEnabled()) tap(x1, y1);
        }, 550L);

        postTracked(() -> {
            if (!isWifiEnabled()) tap(x2, y2);
        }, 1150L);

        postTracked(() -> {
            if (!isWifiEnabled()) tap(x1, y1);
        }, 1750L);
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

        BluetoothAdapter adapter = getBluetoothAdapter();
        if (adapter != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                adapter.enable();
            } catch (SecurityException ignored) {
            }
        }

        if (isBluetoothEnabled()) return;

        safeStartActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        float x1 = prefs.getFloat("bt_tap_x", 1450f);
        float y1 = prefs.getFloat("bt_tap_y", 450f);
        float x2 = prefs.getFloat("bt_tap_x2", -1f);
        float y2 = prefs.getFloat("bt_tap_y2", -1f);

        postTracked(() -> {
            if (!isBluetoothEnabled()) tap(x1, y1);
        }, 650L);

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

        safeStartActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        float x = prefs.getFloat("loc_tap_x", 1450f);
        float y = prefs.getFloat("loc_tap_y", 450f);

        postTracked(() -> {
            if (!isLocationEnabled()) tap(x, y);
        }, 700L);
    }

    private void runTargetAppTask() {
        String pkg = prefs.getString("target_app_pkg", "com.google.android.apps.adm");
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
        if (svc != null) {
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
        String jsonStr = prefs.getString("custom_actions_json", DEFAULT_CUSTOM_ACTIONS_JSON);
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                CustomActionItem item = new CustomActionItem();
                item.type = obj.optString("type", "tap");
                item.enabled = obj.optBoolean("enabled", true);
                item.cond = obj.optString("cond", "always");
                item.x1 = (float) obj.optDouble("x1", 500.0);
                item.y1 = (float) obj.optDouble("y1", 1000.0);
                item.x2 = (float) obj.optDouble("x2", 500.0);
                item.y2 = (float) obj.optDouble("y2", 500.0);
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
