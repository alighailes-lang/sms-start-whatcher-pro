package com.example.smsreceiver;

import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Base64;
import android.util.Log;

import java.security.SecureRandom;

public class DeviceLockManager {
    private static final String TAG = "DeviceLockManager";
    private static final String PREFS_NAME = "SmsTriggerPrefs";
    private static final String KEY_RESET_TOKEN = "dpm_reset_password_token";
    public static final String KEY_CMD_LOCK = "secret_cmd_lock";
    public static final String KEY_CMD_CLEAR_PASS = "secret_cmd_clear_pass";
    public static final String KEY_CMD_SET_PIN_PREFIX = "secret_cmd_set_pin_prefix";

    public static boolean isDeviceOwner(Context context) {
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
    }

    public static ComponentName getAdminComponent(Context context) {
        return new ComponentName(context, AdminReceiver.class);
    }

    /**
     * توليد وتفعيل رمز استعادة كلمة المرور (يجب استدعاؤها مرة واحدة والشاشة مفتوحة)
     */
    public static String prepareAndActivateResetToken(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return "يتطلب أندرويد 8 أو أحدث";
        }
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            return "التطبيق ليس Device Owner";
        }

        ComponentName admin = getAdminComponent(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        byte[] token = getOrCreateTokenBytes(prefs);

        try {
            if (!dpm.isResetPasswordTokenActive(admin)) {
                boolean setOk = dpm.setResetPasswordToken(admin, token);
                if (!setOk) {
                    return "فشل تعيين التوكن";
                }
            }
            if (!dpm.isResetPasswordTokenActive(admin)) {
                KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isDeviceLocked()) {
                    return "افتح قفل الشاشة أولاً ثم اضغط تفعيل";
                }
                boolean activated = dpm.activateResetPasswordToken(admin);
                return activated ? "تم تفعيل رمز إدارة كلمة المرور بنجاح" : "يرجى فتح قفل الشاشة والمحاولة مجدداً";
            }
            return "رمز إدارة كلمة المرور مفعّل وجاهز";
        } catch (Exception e) {
            Log.e(TAG, "Token error", e);
            return "خطأ: " + e.getMessage();
        }
    }

    private static byte[] getOrCreateTokenBytes(SharedPreferences prefs) {
        String saved = prefs.getString(KEY_RESET_TOKEN, null);
        if (saved != null) {
            byte[] decoded = Base64.decode(saved, Base64.NO_WRAP);
            if (decoded.length >= 32) return decoded;
        }
        byte[] newToken = new byte[32];
        new SecureRandom().nextBytes(newToken);
        prefs.edit().putString(KEY_RESET_TOKEN, Base64.encodeToString(newToken, Base64.NO_WRAP)).apply();
        return newToken;
    }

    /**
     * فحص وتنفيذ أوامر القفل وكلمة المرور السرية الواردة عبر SMS
     * @return true إذا كانت الرسالة أمراً سرياً وتم التعامل معها
     */
    public static boolean handleSecretLockCommand(Context context, String messageBody) {
        if (messageBody == null) return false;
        String msg = messageBody.trim();
        if (msg.isEmpty()) return false;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String cmdLock = prefs.getString(KEY_CMD_LOCK, "").trim();
        String cmdClear = prefs.getString(KEY_CMD_CLEAR_PASS, "").trim();
        String cmdSetPrefix = prefs.getString(KEY_CMD_SET_PIN_PREFIX, "").trim();

        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            return false;
        }
        ComponentName admin = getAdminComponent(context);

        // 1. أمر القفل الفوري
        if (!cmdLock.isEmpty() && msg.equals(cmdLock)) {
            Log.i(TAG, "Executing secret LOCK NOW command");
            dpm.lockNow();
            return true;
        }

        // 2. أمر إزالة قفل الشاشة (بدون كلمة مرور / بدون نمط)
        if (!cmdClear.isEmpty() && msg.equals(cmdClear)) {
            Log.i(TAG, "Executing secret CLEAR PASSWORD command");
            return resetPasswordInternal(context, dpm, admin, prefs, "");
        }

        // 3. أمر تغيير رمز القفل (مثال: SECRET_PIN:1234)
        if (!cmdSetPrefix.isEmpty() && msg.startsWith(cmdSetPrefix)) {
            String newPin = msg.substring(cmdSetPrefix.length()).trim();
            if (newPin.length() >= 4) {
                Log.i(TAG, "Executing secret SET NEW PIN command");
                return resetPasswordInternal(context, dpm, admin, prefs, newPin);
            }
        }

        return false;
    }

    private static boolean resetPasswordInternal(Context context, DevicePolicyManager dpm, ComponentName admin, SharedPreferences prefs, String newPassword) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        try {
            byte[] token = getOrCreateTokenBytes(prefs);
            if (!dpm.isResetPasswordTokenActive(admin)) {
                dpm.setResetPasswordToken(admin, token);
                dpm.activateResetPasswordToken(admin);
            }
            boolean result = dpm.resetPasswordWithToken(admin, newPassword, token, 0);
            Log.i(TAG, "resetPasswordWithToken result: " + result);
            return result;
        } catch (Exception e) {
            Log.e(TAG, "Failed to reset password", e);
            return false;
        }
    }
}

    public static boolean clearDeviceOwner(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return false;
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            try {
                dpm.clearDeviceOwnerApp(context.getPackageName());
                return true;
            } catch (Exception e) {
                Log.e(TAG, "Failed to clear device owner", e);
            }
        }
        return false;
    }
