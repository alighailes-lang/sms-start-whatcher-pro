package com.example.smsreceiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.telephony.SmsMessage;

import java.util.HashSet;
import java.util.Set;

public class SmsReceiver extends BroadcastReceiver {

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
        Set<String> allowedNumbers = prefs.getStringSet(KEY_ALLOWED_NUMBERS, new HashSet<>());

        for (Object pdu : pdus) {
            SmsMessage msg = SmsMessage.createFromPdu((byte[]) pdu, format);
            if (msg == null) continue;

            String sender = msg.getDisplayOriginatingAddress();
            if (sender == null) sender = msg.getOriginatingAddress();
            if (!isNumberAllowed(sender, allowedNumbers)) continue;

            String body = msg.getMessageBody();
            String command = parseCommand(body);
            if (command != null) {
                Intent triggerIntent = new Intent(context, WifiTriggerActivity.class);
                triggerIntent.putExtra(EXTRA_SMS_COMMAND, command);
                triggerIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                context.startActivity(triggerIntent);
                break;
            }
        }
    }

    public static String normalizeDigits(String phone) {
        if (phone == null) return "";
        return phone.replaceAll("[^0-9]", "");
    }

    public static boolean isNumberAllowed(String sender, Set<String> allowedNumbers) {
        if (allowedNumbers == null || allowedNumbers.isEmpty()) return false;
        String normSender = normalizeDigits(sender);
        if (normSender.isEmpty()) return false;

        for (String allowed : allowedNumbers) {
            String normAllowed = normalizeDigits(allowed);
            if (normAllowed.isEmpty()) continue;
            if (normSender.equals(normAllowed)) return true;

            int minLen = Math.min(normSender.length(), normAllowed.length());
            if (minLen >= 9) {
                String tailA = normSender.substring(normSender.length() - 9);
                String tailB = normAllowed.substring(normAllowed.length() - 9);
                if (tailA.equals(tailB)) return true;
            }
        }
        return false;
    }

    public static String parseCommand(String body) {
        if (body == null) return null;
        String upper = body.trim().toUpperCase();
        String[] tokens = upper.split("\\s+");
        for (String token : tokens) {
            String clean = token.replaceAll("[^A-Z]", "");
            if ("START".equals(clean) || "DATA".equals(clean) || "WIFI".equals(clean)
                    || "BT".equals(clean) || "LOC".equals(clean)) {
                return clean;
            }
        }
        return null;
    }
}