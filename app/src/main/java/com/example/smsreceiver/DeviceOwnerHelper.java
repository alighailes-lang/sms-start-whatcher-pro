package com.example.smsreceiver;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;

public final class DeviceOwnerHelper {

    private DeviceOwnerHelper() {
    }

    public static ComponentName getAdminComponent(Context context) {
        return new ComponentName(context, AdminReceiver.class);
    }

    public static boolean isDeviceOwner(Context context) {
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
    }

    public static boolean isAdminActive(Context context) {
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm != null && dpm.isAdminActive(getAdminComponent(context));
    }

    public static String clearDeviceOwner(Context context) {
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm == null) return "Device policy service unavailable";
        if (!dpm.isDeviceOwnerApp(context.getPackageName())) return "Not Device Owner";

        ComponentName admin = getAdminComponent(context);
        try {
            dpm.clearDeviceOwnerApp(context.getPackageName());
            String result = "Device Owner cleared";
            try {
                if (dpm.isAdminActive(admin)) {
                    dpm.removeActiveAdmin(admin);
                    result += "; admin deactivated";
                }
            } catch (Exception e) {
                result += "; admin deactivation failed: " + e.getMessage();
            }
            return result;
        } catch (Exception e) {
            return "Failed to clear Device Owner: " + e.getMessage();
        }
    }

    public static String getDeviceOwnerStatus(Context context) {
        if (isDeviceOwner(context)) return "Device Owner";
        if (isAdminActive(context)) return "Active Admin";
        return "Standard";
    }
}
