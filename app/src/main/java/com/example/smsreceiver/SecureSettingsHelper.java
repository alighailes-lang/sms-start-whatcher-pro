package com.example.smsreceiver;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

public final class SecureSettingsHelper {

    private static final String TAG = "SecureSettingsHelper";

    private SecureSettingsHelper() {
    }

    public static boolean hasWriteSecureSettings(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean setAirplaneMode(Context context, boolean enabled) {
        if (ShizukuHelper.isAvailable()) {
            String cmd = "settings put global airplane_mode_on " + (enabled ? 1 : 0)
                    + " && am broadcast -a android.intent.action.AIRPLANE_MODE --ez state " + enabled;
            if (ShizukuHelper.runShellCommand(cmd)) return true;
        }
        if (!hasWriteSecureSettings(context)) return false;
        try {
            Settings.Global.putInt(context.getContentResolver(),
                    Settings.Global.AIRPLANE_MODE_ON, enabled ? 1 : 0);
        } catch (Exception e) {
            return false;
        }
        return isAirplaneModeEnabled(context) == enabled;
    }

    public static boolean isAirplaneModeEnabled(Context context) {
        return Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
    }

    public static boolean setWifiEnabled(Context context, boolean enabled) {
        if (ShizukuHelper.isAvailable()
                && ShizukuHelper.runShellCommand("svc wifi " + (enabled ? "enable" : "disable"))) {
            return true;
        }
        if (!hasWriteSecureSettings(context)) {
            Log.i(TAG, "setWifiEnabled(" + enabled + "): Shizuku failed and WRITE_SECURE_SETTINGS not granted");
            return false;
        }
        Log.i(TAG, "setWifiEnabled(" + enabled + "): trying WRITE_SECURE_SETTINGS fallback");
        try {
            Settings.Global.putInt(context.getContentResolver(), "wifi_on", enabled ? 1 : 0);
        } catch (Exception e) {
            Log.i(TAG, "setWifiEnabled(" + enabled + "): WRITE_SECURE_SETTINGS failed: " + e);
            return false;
        }
        WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return wm != null && wm.isWifiEnabled() == enabled;
    }

    public static boolean setMobileDataEnabled(Context context, boolean enabled) {
        if (ShizukuHelper.isAvailable()
                && ShizukuHelper.runShellCommand("svc data " + (enabled ? "enable" : "disable"))) {
            return true;
        }
        if (!hasWriteSecureSettings(context)) {
            Log.i(TAG, "setMobileDataEnabled(" + enabled + "): Shizuku failed and WRITE_SECURE_SETTINGS not granted");
            return false;
        }
        Log.i(TAG, "setMobileDataEnabled(" + enabled + "): trying WRITE_SECURE_SETTINGS fallback");
        try {
            Settings.Global.putInt(context.getContentResolver(), "mobile_data", enabled ? 1 : 0);
        } catch (Exception e) {
            Log.i(TAG, "setMobileDataEnabled(" + enabled + "): WRITE_SECURE_SETTINGS failed: " + e);
            return false;
        }
        return isMobileDataEnabled(context) == enabled;
    }

    public static boolean isMobileDataEnabled(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), "mobile_data", 0) == 1;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean setBluetoothEnabled(Context context, boolean enabled) {
        if (ShizukuHelper.isAvailable()) {
            if (ShizukuHelper.runShellCommand("cmd bluetooth_manager " + (enabled ? "enable" : "disable"))) {
                return true;
            }
            if (ShizukuHelper.runShellCommand("svc bluetooth " + (enabled ? "enable" : "disable"))) {
                return true;
            }
        }
        Log.i(TAG, "setBluetoothEnabled(" + enabled + "): Shizuku path failed; falling back to accessibility");
        return false;
    }

    public static boolean setLocationEnabled(Context context, boolean enabled) {
        if (ShizukuHelper.isAvailable()) {
            String cmd = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? "cmd location set-location-enabled " + enabled
                    : "settings put secure location_mode " + (enabled ? 3 : 0);
            if (ShizukuHelper.runShellCommand(cmd)) return true;
        }
        if (!hasWriteSecureSettings(context)) return false;
        try {
            Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.LOCATION_MODE,
                    enabled ? Settings.Secure.LOCATION_MODE_HIGH_ACCURACY : Settings.Secure.LOCATION_MODE_OFF);
        } catch (Exception e) {
            return false;
        }
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return lm.isLocationEnabled() == enabled;
        }
        boolean gps = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean net = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        return (gps || net) == enabled;
    }
}
