package com.example.smsreceiver;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;
import android.util.Log;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public class SmsReceiver extends BroadcastReceiver {

    private static final String TAG = "SmsReceiver";
    public static final String PREFS_NAME = "sms_config";
    public static final String KEY_ALLOWED_NUMBERS = "allowed_numbers";
    public static final String EXTRA_SMS_COMMAND = "sms_command";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) {
            return;
        }

        Bundle bundle = intent.getExtras();
        if (bundle == null) return;

        Object[] pdus = (Object[]) bundle.get("pdus");
        if (pdus == null || pdus.length == 0) return;

        String format = bundle.getString("format");
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        Set<String> allowedNumbers = prefs.getStringSet(KEY_ALLOWED_NUMBERS, new LinkedHashSet<>());

        for (Object pdu : pdus) {
            SmsMessage msg = SmsMessage.createFromPdu((byte[]) pdu, format);
            if (msg == null) continue;

            String sender = msg.getDisplayOriginatingAddress();
            if (sender == null) sender = msg.getOriginatingAddress();
            if (!isNumberAllowed(sender, allowedNumbers)) {
                Log.i(TAG, "Ignoring SMS: sender not in allowlist");
                continue;
            }

            String body = msg.getMessageBody();
            String command = parseCommand(body);
            if (command == null) {
                Log.i(TAG, "Ignoring SMS: unrecognized command");
                continue;
            }
            Log.i(TAG, "Parsed command=" + command + " from=" + sender);
            if ("LOCK".equals(command)) {
                boolean locked = WifiClickService.lockScreen();
                Log.i(TAG, "LOCK branch: WifiClickService.lockScreen() result=" + locked);
                break;
            }
            if ("STATUS".equals(command)) {
                Log.i(TAG, "STATUS branch: sending status reply");
                sendSmsReply(context, sender, buildStatus(context));
                break;
            }
            if ("CLEAR_DO".equals(command)) {
                String result = DeviceOwnerHelper.clearDeviceOwner(context);
                Log.i(TAG, "CLEAR_DO branch: result=" + result);
                sendSmsReply(context, sender, result);
                break;
            }
            Log.i(TAG, "Trigger branch: launching WifiTriggerActivity command=" + command);
            Intent triggerIntent = new Intent(context, WifiTriggerActivity.class);
            triggerIntent.putExtra(EXTRA_SMS_COMMAND, command);
            triggerIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(triggerIntent);
            break;
        }
    }

    public static String normalizeDigits(String phone) {
        if (phone == null) return "";
        return phone.replaceAll("[^0-9]", "");
    }

    public static String formatAlgerianNumber(String raw) {
        if (raw == null) return "";
        String digits = normalizeDigits(raw);
        if (digits.isEmpty()) return "";
        if (digits.startsWith("00213")) {
            return "+213" + digits.substring(5);
        }
        if (digits.startsWith("213")) {
            return "+213" + digits.substring(3);
        }
        if (digits.startsWith("0")) {
            return "+213" + digits.substring(1);
        }
        if (raw.trim().startsWith("+")) {
            return "+" + digits;
        }
        return "+213" + digits;
    }

    public static boolean isNumberAllowed(String sender, Set<String> allowedNumbers) {
        if (allowedNumbers == null || allowedNumbers.isEmpty()) return false;
        String normSender = normalizeDigits(formatAlgerianNumber(sender));
        if (normSender.isEmpty()) return false;

        for (String allowed : allowedNumbers) {
            String normAllowed = normalizeDigits(formatAlgerianNumber(allowed));
            if (normAllowed.isEmpty()) continue;
            if (normSender.equals(normAllowed)) return true;
        }
        return false;
    }

    public static String parseCommand(String body) {
        if (body == null) return null;
        String trimmed = body.trim();
        if (trimmed.isEmpty()) return null;

        char first = trimmed.charAt(0);
        char last = trimmed.charAt(trimmed.length() - 1);
        if (first == last && trimmed.length() > 2 && "#[!*".indexOf(first) >= 0) {
            return normalizeCommand(trimmed.substring(1, trimmed.length() - 1));
        }
        return normalizeCommand(trimmed);
    }

    private static String normalizeCommand(String raw) {
        if (raw == null) return null;
        String token = raw.trim().toUpperCase(Locale.US);
        switch (token) {
            case "START":
            case "DATA":
            case "WIFI":
            case "BT":
            case "LOC":
            case "LOCK":
            case "STATUS":
            case "CLEAR_DO":
                return token;
            default:
                return null;
        }
    }

    private static void sendSmsReply(Context context, String sender, String text) {
        if (sender == null || text == null) return;
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            SmsManager sms;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                sms = context.getSystemService(SmsManager.class);
            } else {
                sms = SmsManager.getDefault();
            }
            if (sms != null) {
                sms.sendTextMessage(sender, null, text, null, null);
            }
        } catch (Exception e) {
            Log.i(TAG, "SMS reply failed: " + e);
        }
    }

    private static String buildStatus(Context context) {
        int battery = -1;
        boolean charging = false;
        try {
            BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            Intent batteryIntent = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent != null) {
                int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                if (battery < 0) {
                    int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                    if (level >= 0 && scale > 0) battery = (int) (level * 100f / scale);
                }
            }
        } catch (Exception ignored) {
        }

        boolean wifi = false;
        boolean bt = false;
        boolean data = false;
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            wifi = wm != null && wm.isWifiEnabled();
        } catch (Exception ignored) {
        }
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm != null ? bm.getAdapter() : BluetoothAdapter.getDefaultAdapter();
            bt = adapter != null && adapter.isEnabled();
        } catch (Exception ignored) {
        }
        try {
            data = Settings.Global.getInt(context.getContentResolver(), "mobile_data", 0) == 1;
        } catch (Exception ignored) {
        }

        return "STATUS battery=" + (battery < 0 ? "?" : battery + "%")
                + " charging=" + (charging ? "yes" : "no")
                + " wifi=" + (wifi ? "on" : "off")
                + " bt=" + (bt ? "on" : "off")
                + " data=" + (data ? "on" : "off");
    }
}
