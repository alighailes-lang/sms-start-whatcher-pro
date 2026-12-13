package com.example.smsreceiver;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERMISSIONS = 101;
    private static final int REQ_CAPTURE = 102;

    private static final int COLOR_BG = Color.parseColor("#070F1C");
    private static final int COLOR_CARD = Color.parseColor("#0F1E33");
    private static final int COLOR_INPUT = Color.parseColor("#182C47");
    private static final int COLOR_BORDER = Color.parseColor("#243E61");
    private static final int COLOR_BLUE = Color.parseColor("#0EA5E9");
    private static final int COLOR_GREEN = Color.parseColor("#10B981");
    private static final int COLOR_PURPLE = Color.parseColor("#8B5CF6");
    private static final int COLOR_RED = Color.parseColor("#EF4444");
    private static final int COLOR_TEXT = Color.parseColor("#F1F5F9");
    private static final int COLOR_MUTED = Color.parseColor("#94A3B8");

    private static final String[] CONDITIONS = {
            "always", "ringer_silent", "ringer_vibrate", "ringer_normal",
            "bt_on", "bt_off", "wifi_on", "wifi_off",
            "data_on", "data_off", "loc_on", "loc_off"
    };

    private SharedPreferences prefs;
    private LinearLayout permissionsStatusContainer;
    private Button btnTimingMode;
    private EditText etNewNumber;
    private LinearLayout numbersListContainer;
    private EditText etCommaNumbers;
    private EditText etDeviceLabel;
    private final List<String> allowedNumbers = new ArrayList<>();

    private boolean enData;
    private Button btnToggleData;
    private EditText etDataX1, etDataY1, etDataX2, etDataY2, etDataDelay;

    private boolean enWifi;
    private Button btnToggleWifi;
    private EditText etWifiX1, etWifiY1, etWifiX2, etWifiY2, etWifiDelay;

    private boolean enBt;
    private Button btnToggleBt;
    private EditText etBtX1, etBtY1, etBtX2, etBtY2, etBtDelay;

    private boolean enLoc;
    private Button btnToggleLoc;
    private EditText etLocX, etLocY, etLocDelay;
    private boolean enApp;
    private Button btnToggleApp;
    private EditText etTargetPkg, etAppDelay;

    private final List<JSONObject> customActions = new ArrayList<>();
    private LinearLayout customActionsContainer;
    private Spinner spActionCond;
    private EditText etActX1, etActY1, etActX2, etActY2, etActRepeat, etActDelay;

    private boolean use3sGap;
    private String activeCaptureTarget = "wifi";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE);
        initializeDefaultsIfFirstRun();
        loadStateFromPrefs();
        buildUi();
        showFirstLaunchPermissionGuide();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionsChecklist();
    }

    private void initializeDefaultsIfFirstRun() {
        if (prefs.getBoolean("defaults_initialized_v2", false)) return;
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean("defaults_initialized_v2", true);
        editor.putBoolean("use_3s_gap", false);
        editor.putStringSet(SmsReceiver.KEY_ALLOWED_NUMBERS, SmsReceiver.getDefaultAllowedNumbers());
        editor.putString("device_label", "Ghailes Ali");
        editor.putBoolean("en_data", true);
        editor.putFloat("data_tap_x", 1175f);
        editor.putFloat("data_tap_y", 2275f);
        editor.putFloat("data_tap_x2", 1175f);
        editor.putFloat("data_tap_y2", 2775f);
        editor.putLong("data_delay", 3000L);
        editor.putBoolean("en_wifi", true);
        editor.putFloat("tap_x", 1175f);
        editor.putFloat("tap_y", 2500f);
        editor.putFloat("tap_x2", 1175f);
        editor.putFloat("tap_y2", 2875f);
        editor.putLong("wifi_delay", 6000L);
        editor.putBoolean("en_bt", true);
        editor.putFloat("bt_tap_x", 1450f);
        editor.putFloat("bt_tap_y", 450f);
        editor.putFloat("bt_tap_x2", -1f);
        editor.putFloat("bt_tap_y2", -1f);
        editor.putLong("bt_delay", 12000L);
        editor.putBoolean("en_loc", true);
        editor.putFloat("loc_tap_x", 1450f);
        editor.putFloat("loc_tap_y", 450f);
        editor.putLong("loc_delay", 15000L);
        editor.putBoolean("en_app", true);
        editor.putString("target_app_pkg", "com.google.android.apps.adm");
        editor.putLong("app_delay", 18000L);
        editor.putString("custom_actions_json", WifiTriggerActivity.DEFAULT_CUSTOM_ACTIONS_JSON);
        editor.apply();
    }

    private void showFirstLaunchPermissionGuide() {
        if (prefs.getBoolean("first_launch_perm_prompt_shown", false)) {
            requestAllRuntimePermissions();
            return;
        }
        prefs.edit().putBoolean("first_launch_perm_prompt_shown", true).apply();
        new AlertDialog.Builder(this)
                .setTitle("Required Permissions Setup")
                .setMessage("Grant all permissions so SMS Start Trigger Pro works when locked or lost:\n\n"
                        + "1. SMS (Receive SMS commands)\n"
                        + "2. Location & Bluetooth\n"
                        + "3. Accessibility Service\n"
                        + "4. Display Over Other Apps\n"
                        + "5. Ignore Battery Optimizations")
                .setCancelable(false)
                .setPositiveButton("Grant All Permissions", (d, w) -> requestAllRuntimePermissions())
                .setNegativeButton("Later", null)
                .show();
    }

    private void requestAllRuntimePermissions() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.RECEIVE_SMS);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_PERMISSIONS);
        }
        refreshPermissionsChecklist();
    }

    private boolean isAccessibilityEnabled() {
        ComponentName expected = new ComponentName(this, WifiClickService.class);
        String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null || enabled.isEmpty()) return false;
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        while (splitter.hasNext()) {
            ComponentName cn = ComponentName.unflattenFromString(splitter.next());
            if (cn != null && cn.equals(expected)) return true;
        }
        return false;
    }

    private boolean isBatteryOptimizationIgnored() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private boolean canDrawOverlays() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return Settings.canDrawOverlays(this);
    }

    private void loadStateFromPrefs() {
        use3sGap = prefs.getBoolean("use_3s_gap", false);
        allowedNumbers.clear();
        Set<String> saved = prefs.getStringSet(SmsReceiver.KEY_ALLOWED_NUMBERS, SmsReceiver.getDefaultAllowedNumbers());
        if (saved != null) {
            for (String s : saved) addNumberIfMissing(s);
        }
        enData = prefs.getBoolean("en_data", true);
        enWifi = prefs.getBoolean("en_wifi", true);
        enBt = prefs.getBoolean("en_bt", true);
        enLoc = prefs.getBoolean("en_loc", true);
        enApp = prefs.getBoolean("en_app", true);
        customActions.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString("custom_actions_json", WifiTriggerActivity.DEFAULT_CUSTOM_ACTIONS_JSON));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) customActions.add(obj);
            }
        } catch (JSONException ignored) {
        }
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(COLOR_BG);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(14), dp(14), dp(28));
        sv.addView(root);
        root.addView(buildPermissionsCard());
        root.addView(spacer(12));
        root.addView(buildHeaderAndNumbersCard());
        root.addView(spacer(12));
        root.addView(buildDataCard());
        root.addView(spacer(12));
        root.addView(buildWifiCard());
        root.addView(spacer(12));
        root.addView(buildBluetoothCard());
        root.addView(spacer(12));
        root.addView(buildLocationAndAppCard());
        root.addView(spacer(12));
        root.addView(buildCustomActionsCard());
        root.addView(spacer(14));
        root.addView(buildControlsCard());
        setContentView(sv);
    }

    private View buildPermissionsCard() {
        LinearLayout card = createCard();
        TextView title = new TextView(this);
        title.setText("Permissions & System Access");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Tap Grant on any missing permission below:");
        sub.setTextColor(COLOR_MUTED);
        sub.setTextSize(12f);
        sub.setPadding(0, dp(2), 0, dp(8));
        card.addView(sub);

        permissionsStatusContainer = new LinearLayout(this);
        permissionsStatusContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(permissionsStatusContainer);
        refreshPermissionsChecklist();
        return card;
    }

    private void refreshPermissionsChecklist() {
        if (permissionsStatusContainer == null) return;
        permissionsStatusContainer.removeAllViews();
        boolean smsOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean locOk = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean btOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        permissionsStatusContainer.addView(permissionRow("Receive SMS", smsOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Location Access", locOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Bluetooth Connect", btOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Accessibility Service", isAccessibilityEnabled(),
                () -> safeOpenSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        permissionsStatusContainer.addView(permissionRow("Display Over Other Apps", canDrawOverlays(), () -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                safeOpenSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }));
        permissionsStatusContainer.addView(permissionRow("Ignore Battery Optimizations", isBatteryOptimizationIgnored(), () -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                safeOpenSettings(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        }));
    }

    private View permissionRow(String label, boolean granted, Runnable onGrantClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(inputDrawable());
        row.setPadding(dp(10), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(13f);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btn = createCompactButton(granted ? "Granted ✓" : "Grant", granted ? COLOR_GREEN : COLOR_RED);
        btn.setOnClickListener(v -> onGrantClick.run());
        row.addView(btn);
        return row;
    }

    private void safeOpenSettings(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Unable to open system settings", Toast.LENGTH_SHORT).show();
        }
    }

    private View buildHeaderAndNumbersCard() {
        LinearLayout card = createCard();
        TextView title = new TextView(this);
        title.setText("SMS Start Trigger Pro");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView cmdInfo = new TextView(this);
        cmdInfo.setText("Commands: START, DATA, WIFI, BT, LOC");
        cmdInfo.setTextColor(COLOR_BLUE);
        cmdInfo.setTextSize(13f);
        cmdInfo.setPadding(0, dp(4), 0, dp(10));
        card.addView(cmdInfo);

        btnTimingMode = createActionButton(use3sGap ? "Timing: 3s Gap (Ordered)" : "Timing: Custom Delay", use3sGap ? COLOR_PURPLE : COLOR_BLUE);
        btnTimingMode.setOnClickListener(v -> {
            use3sGap = !use3sGap;
            btnTimingMode.setText(use3sGap ? "Timing: 3s Gap (Ordered)" : "Timing: Custom Delay");
            btnTimingMode.setBackground(pillDrawable(use3sGap ? COLOR_PURPLE : COLOR_BLUE, 10));
        });
        card.addView(btnTimingMode);

        card.addView(spacer(12));
        card.addView(sectionLabel("Trusted Phone Numbers (Auto +213)"));
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        etNewNumber = createInput("05... / 06... / 07... or +213...", InputType.TYPE_CLASS_PHONE);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.rightMargin = dp(8);
        addRow.addView(etNewNumber, inputLp);

        Button btnAddNum = createActionButton("Add", COLOR_GREEN);
        btnAddNum.setOnClickListener(v -> {
            String raw = etNewNumber.getText().toString().trim();
            if (!raw.isEmpty()) {
                addNumberIfMissing(raw);
                etNewNumber.setText("");
                refreshNumbersList();
                syncCommaFieldFromList();
            }
        });
        addRow.addView(btnAddNum);
        card.addView(addRow);

        numbersListContainer = new LinearLayout(this);
        numbersListContainer.setOrientation(LinearLayout.VERTICAL);
        numbersListContainer.setPadding(0, dp(8), 0, dp(4));
        card.addView(numbersListContainer);
        refreshNumbersList();

        card.addView(sectionLabel("Comma-Separated Numbers"));
        etCommaNumbers = createInput("+213561763735, +213549483115", InputType.TYPE_CLASS_TEXT);
        syncCommaFieldFromList();
        card.addView(etCommaNumbers);

        card.addView(spacer(8));
        card.addView(sectionLabel("Device Label"));
        etDeviceLabel = createInput("Ghailes Ali", InputType.TYPE_CLASS_TEXT);
        etDeviceLabel.setText(prefs.getString("device_label", "Ghailes Ali"));
        card.addView(etDeviceLabel);
        return card;
    }

    private void addNumberIfMissing(String raw) {
        String formatted = SmsReceiver.formatAlgerianNumber(raw);
        if (formatted.isEmpty()) return;
        for (String existing : allowedNumbers) {
            if (existing.equals(formatted)) return;
        }
        allowedNumbers.add(formatted);
    }

    private void syncCommaFieldFromList() {
        if (etCommaNumbers == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < allowedNumbers.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(allowedNumbers.get(i));
        }
        etCommaNumbers.setText(sb.toString());
    }

    private void refreshNumbersList() {
        numbersListContainer.removeAllViews();
        for (int i = 0; i < allowedNumbers.size(); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(inputDrawable());
            row.setPadding(dp(12), dp(8), dp(8), dp(8));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(6);
            row.setLayoutParams(rowLp);

            TextView tv = new TextView(this);
            tv.setText(allowedNumbers.get(i));
            tv.setTextColor(COLOR_TEXT);
            tv.setTextSize(14f);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button btnDel = createCompactButton("✕", COLOR_RED);
            btnDel.setOnClickListener(v -> {
                allowedNumbers.remove(idx);
                refreshNumbersList();
                syncCommaFieldFromList();
            });
            row.addView(btnDel);
            numbersListContainer.addView(row);
        }
    }

    private View buildDataCard() {
        LinearLayout card = createCard();
        btnToggleData = createStatusButton(enData);
        btnToggleData.setOnClickListener(v -> {
            enData = !enData;
            updateStatusButton(btnToggleData, enData);
        });
        card.addView(moduleHeader("1. Mobile Data", btnToggleData, "Pick Data Tap", "data"));

        etDataX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataX1.setText(formatFloat(prefs.getFloat("data_tap_x", 1175f)));
        etDataY1.setText(formatFloat(prefs.getFloat("data_tap_y", 2275f)));
        etDataX2.setText(formatFloat(prefs.getFloat("data_tap_x2", 1175f)));
        etDataY2.setText(formatFloat(prefs.getFloat("data_tap_y2", 2775f)));

        card.addView(fourInputRow("X1", etDataX1, "Y1", etDataY1, "X2", etDataX2, "Y2", etDataY2));
        card.addView(spacer(8));
        card.addView(sectionLabel("Data Delay (ms)"));
        etDataDelay = createInput("3000", InputType.TYPE_CLASS_NUMBER);
        etDataDelay.setText(String.valueOf(prefs.getLong("data_delay", 3000L)));
        card.addView(etDataDelay);
        return card;
    }

    private View buildWifiCard() {
        LinearLayout card = createCard();
        btnToggleWifi = createStatusButton(enWifi);
        btnToggleWifi.setOnClickListener(v -> {
            enWifi = !enWifi;
            updateStatusButton(btnToggleWifi, enWifi);
        });
        card.addView(moduleHeader("2. Wi-Fi", btnToggleWifi, "Pick Wi-Fi Tap", "wifi"));

        etWifiX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiX1.setText(formatFloat(prefs.getFloat("tap_x", 1175f)));
        etWifiY1.setText(formatFloat(prefs.getFloat("tap_y", 2500f)));
        etWifiX2.setText(formatFloat(prefs.getFloat("tap_x2", 1175f)));
        etWifiY2.setText(formatFloat(prefs.getFloat("tap_y2", 2875f)));

        card.addView(fourInputRow("X1", etWifiX1, "Y1", etWifiY1, "X2", etWifiX2, "Y2", etWifiY2));
        card.addView(spacer(8));
        card.addView(sectionLabel("Wi-Fi Delay (ms)"));
        etWifiDelay = createInput("6000", InputType.TYPE_CLASS_NUMBER);
        etWifiDelay.setText(String.valueOf(prefs.getLong("wifi_delay", 6000L)));
        card.addView(etWifiDelay);
        return card;
    }

    private View buildBluetoothCard() {
        LinearLayout card = createCard();
        btnToggleBt = createStatusButton(enBt);
        btnToggleBt.setOnClickListener(v -> {
            enBt = !enBt;
            updateStatusButton(btnToggleBt, enBt);
        });
        card.addView(moduleHeader("3. Bluetooth", btnToggleBt, "Pick BT Tap", "bt"));

        etBtX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtX1.setText(formatFloat(prefs.getFloat("bt_tap_x", 1450f)));
        etBtY1.setText(formatFloat(prefs.getFloat("bt_tap_y", 450f)));
        float btX2 = prefs.getFloat("bt_tap_x2", -1f);
        float btY2 = prefs.getFloat("bt_tap_y2", -1f);
        etBtX2.setText(btX2 >= 0f ? formatFloat(btX2) : "");
        etBtY2.setText(btY2 >= 0f ? formatFloat(btY2) : "");

        card.addView(fourInputRow("X1", etBtX1, "Y1", etBtY1, "X2", etBtX2, "Y2", etBtY2));
        card.addView(spacer(8));
        card.addView(sectionLabel("Bluetooth Delay (ms)"));
        etBtDelay = createInput("12000", InputType.TYPE_CLASS_NUMBER);
        etBtDelay.setText(String.valueOf(prefs.getLong("bt_delay", 12000L)));
        card.addView(etBtDelay);
        return card;
    }

    private View buildLocationAndAppCard() {
        LinearLayout card = createCard();
        LinearLayout locHeader = new LinearLayout(this);
        locHeader.setOrientation(LinearLayout.HORIZONTAL);
        locHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView locTitle = new TextView(this);
        locTitle.setText("4. Location & App");
        locTitle.setTextColor(COLOR_TEXT);
        locTitle.setTextSize(16f);
        locTitle.setTypeface(Typeface.DEFAULT_BOLD);
        locHeader.addView(locTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnToggleLoc = createStatusButton(enLoc);
        btnToggleLoc.setOnClickListener(v -> {
            enLoc = !enLoc;
            updateStatusButton(btnToggleLoc, enLoc);
        });
        locHeader.addView(btnToggleLoc);
        card.addView(locHeader);

        card.addView(spacer(8));
        etLocX = createInput("Loc X", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etLocY = createInput("Loc Y", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etLocX.setText(formatFloat(prefs.getFloat("loc_tap_x", 1450f)));
        etLocY.setText(formatFloat(prefs.getFloat("loc_tap_y", 450f)));
        card.addView(twoInputRow("Loc X", etLocX, "Loc Y", etLocY));

        card.addView(spacer(8));
        card.addView(sectionLabel("Location Delay (ms)"));
        etLocDelay = createInput("15000", InputType.TYPE_CLASS_NUMBER);
        etLocDelay.setText(String.valueOf(prefs.getLong("loc_delay", 15000L)));
        card.addView(etLocDelay);

        card.addView(spacer(14));
        LinearLayout appHeader = new LinearLayout(this);
        appHeader.setOrientation(LinearLayout.HORIZONTAL);
        appHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView appTitle = new TextView(this);
        appTitle.setText("Target App Launch");
        appTitle.setTextColor(COLOR_TEXT);
        appTitle.setTextSize(15f);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        appHeader.addView(appTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnToggleApp = createStatusButton(enApp);
        btnToggleApp.setOnClickListener(v -> {
            enApp = !enApp;
            updateStatusButton(btnToggleApp, enApp);
        });
        appHeader.addView(btnToggleApp);
        card.addView(appHeader);

        card.addView(spacer(8));
        card.addView(sectionLabel("Target package"));
        etTargetPkg = createInput("com.google.android.apps.adm", InputType.TYPE_CLASS_TEXT);
        etTargetPkg.setText(prefs.getString("target_app_pkg", "com.google.android.apps.adm"));
        card.addView(etTargetPkg);

        card.addView(spacer(8));
        card.addView(sectionLabel("App Launch Delay (ms)"));
        etAppDelay = createInput("18000", InputType.TYPE_CLASS_NUMBER);
        etAppDelay.setText(String.valueOf(prefs.getLong("app_delay", 18000L)));
        card.addView(etAppDelay);
        return card;
    }

    private View buildCustomActionsCard() {
        LinearLayout card = createCard();
        TextView title = new TextView(this);
        title.setText("5. Custom Actions");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        customActionsContainer = new LinearLayout(this);
        customActionsContainer.setOrientation(LinearLayout.VERTICAL);
        customActionsContainer.setPadding(0, dp(10), 0, dp(8));
        card.addView(customActionsContainer);
        refreshCustomActionsList();

        card.addView(sectionLabel("Condition"));
        spActionCond = new Spinner(this);
        spActionCond.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CONDITIONS));
        spActionCond.setBackground(inputDrawable());
        spActionCond.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.addView(spActionCond);

        card.addView(spacer(8));
        etActX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etActY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etActX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etActY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        card.addView(fourInputRow("X1", etActX1, "Y1", etActY1, "X2", etActX2, "Y2", etActY2));

        card.addView(spacer(8));
        etActRepeat = createInput("1", InputType.TYPE_CLASS_NUMBER);
        etActDelay = createInput("500", InputType.TYPE_CLASS_NUMBER);
        etActRepeat.setText("1");
        etActDelay.setText("500");
        card.addView(twoInputRow("Repeat (1-20)", etActRepeat, "Delay ms", etActDelay));

        card.addView(spacer(10));
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnAddTap = createActionButton("+ Add Tap", COLOR_BLUE);
        Button btnAddSwipe = createActionButton("+ Add Swipe", COLOR_PURPLE);
        Button btnClearAll = createActionButton("Clear All", COLOR_RED);

        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = dp(6);
        btnAddTap.setOnClickListener(v -> addCustomAction("tap"));
        btnRow.addView(btnAddTap, b1);

        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2.rightMargin = dp(6);
        btnAddSwipe.setOnClickListener(v -> addCustomAction("swipe"));
        btnRow.addView(btnAddSwipe, b2);

        btnClearAll.setOnClickListener(v -> {
            customActions.clear();
            refreshCustomActionsList();
        });
        btnRow.addView(btnClearAll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btnRow);
        return card;
    }

    private void addCustomAction(String type) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("type", type);
            obj.put("enabled", true);
            obj.put("cond", CONDITIONS[spActionCond.getSelectedItemPosition()]);
            obj.put("x1", parseFloatSafe(etActX1.getText().toString(), 500f));
            obj.put("y1", parseFloatSafe(etActY1.getText().toString(), 1200f));
            obj.put("x2", parseFloatSafe(etActX2.getText().toString(), 500f));
            obj.put("y2", parseFloatSafe(etActY2.getText().toString(), 600f));
            obj.put("repeat", Math.max(1, Math.min(20, (int) parseLongSafe(etActRepeat.getText().toString(), 1L))));
            obj.put("delay", Math.max(0L, parseLongSafe(etActDelay.getText().toString(), 500L)));
            customActions.add(obj);
            refreshCustomActionsList();
        } catch (JSONException ignored) {
        }
    }

    private void refreshCustomActionsList() {
        customActionsContainer.removeAllViews();
        for (int i = 0; i < customActions.size(); i++) {
            final int index = i;
            final JSONObject item = customActions.get(i);
            LinearLayout itemCard = new LinearLayout(this);
            itemCard.setOrientation(LinearLayout.VERTICAL);
            itemCard.setBackground(inputDrawable());
            itemCard.setPadding(dp(10), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            itemLp.bottomMargin = dp(8);
            itemCard.setLayoutParams(itemLp);

            String type = item.optString("type", "tap").toUpperCase();
            String cond = item.optString("cond", "always");
            int x1 = (int) item.optDouble("x1", 0), y1 = (int) item.optDouble("y1", 0);
            int x2 = (int) item.optDouble("x2", 0), y2 = (int) item.optDouble("y2", 0);
            int rep = item.optInt("repeat", 1);
            long delay = item.optLong("delay", 0);
            boolean enabled = item.optBoolean("enabled", true);

            TextView summary = new TextView(this);
            String coords = "SWIPE".equals(type) ? ("(" + x1 + "," + y1 + ") -> (" + x2 + "," + y2 + ")") : ("(" + x1 + "," + y1 + ")");
            summary.setText("#" + (index + 1) + "  " + type + "  " + coords + "  x" + rep + "  " + delay + "ms  [" + cond + "]");
            summary.setTextColor(COLOR_TEXT);
            summary.setTextSize(13f);
            itemCard.addView(summary);

            LinearLayout ctrlRow = new LinearLayout(this);
            ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
            ctrlRow.setGravity(Gravity.END);
            ctrlRow.setPadding(0, dp(8), 0, 0);

            Button btnEn = createCompactButton(enabled ? "ON" : "OFF", enabled ? COLOR_GREEN : COLOR_MUTED);
            btnEn.setOnClickListener(v -> {
                try {
                    item.put("enabled", !item.optBoolean("enabled", true));
                    refreshCustomActionsList();
                } catch (JSONException ignored) {
                }
            });
            Button btnUp = createCompactButton("↑", COLOR_BLUE);
            btnUp.setOnClickListener(v -> {
                if (index > 0) {
                    JSONObject prev = customActions.remove(index);
                    customActions.add(index - 1, prev);
                    refreshCustomActionsList();
                }
            });
            Button btnDown = createCompactButton("↓", COLOR_BLUE);
            btnDown.setOnClickListener(v -> {
                if (index < customActions.size() - 1) {
                    JSONObject curr = customActions.remove(index);
                    customActions.add(index + 1, curr);
                    refreshCustomActionsList();
                }
            });
            Button btnDel = createCompactButton("✕", COLOR_RED);
            btnDel.setOnClickListener(v -> {
                customActions.remove(index);
                refreshCustomActionsList();
            });

            ctrlRow.addView(spacedBtn(btnEn, 6));
            ctrlRow.addView(spacedBtn(btnUp, 6));
            ctrlRow.addView(spacedBtn(btnDown, 6));
            ctrlRow.addView(btnDel);
            itemCard.addView(ctrlRow);
            customActionsContainer.addView(itemCard);
        }
    }

    private View buildControlsCard() {
        LinearLayout card = createCard();
        Button btnSave = createActionButton("Save Settings", COLOR_GREEN);
        btnSave.setOnClickListener(v -> {
            saveSettings();
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
        });
        card.addView(btnSave);
        card.addView(spacer(8));

        Button btnTest = createActionButton("Test Trigger (START)", COLOR_BLUE);
        btnTest.setOnClickListener(v -> {
            saveSettings();
            Intent i = new Intent(this, WifiTriggerActivity.class);
            i.putExtra(SmsReceiver.EXTRA_SMS_COMMAND, "START");
            startActivity(i);
        });
        card.addView(btnTest);
        card.addView(spacer(8));

        Button btnAcc = createActionButton("Accessibility Settings", COLOR_PURPLE);
        btnAcc.setOnClickListener(v -> safeOpenSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        card.addView(btnAcc);
        return card;
    }

    private void saveSettings() {
        String commaRaw = etCommaNumbers.getText().toString().trim();
        allowedNumbers.clear();
        if (!commaRaw.isEmpty()) {
            for (String part : commaRaw.split(",")) {
                if (!part.trim().isEmpty()) addNumberIfMissing(part.trim());
            }
        }
        refreshNumbersList();
        syncCommaFieldFromList();

        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean("use_3s_gap", use3sGap);
        editor.putStringSet(SmsReceiver.KEY_ALLOWED_NUMBERS, new LinkedHashSet<>(allowedNumbers));
        editor.putString("device_label", etDeviceLabel.getText().toString().trim());
        editor.putBoolean("en_data", enData);
        editor.putFloat("data_tap_x", parseFloatSafe(etDataX1.getText().toString(), 1175f));
        editor.putFloat("data_tap_y", parseFloatSafe(etDataY1.getText().toString(), 2275f));
        editor.putFloat("data_tap_x2", parseFloatSafe(etDataX2.getText().toString(), 1175f));
        editor.putFloat("data_tap_y2", parseFloatSafe(etDataY2.getText().toString(), 2775f));
        editor.putLong("data_delay", parseLongSafe(etDataDelay.getText().toString(), 3000L));
        editor.putBoolean("en_wifi", enWifi);
        editor.putFloat("tap_x", parseFloatSafe(etWifiX1.getText().toString(), 1175f));
        editor.putFloat("tap_y", parseFloatSafe(etWifiY1.getText().toString(), 2500f));
        editor.putFloat("tap_x2", parseFloatSafe(etWifiX2.getText().toString(), 1175f));
        editor.putFloat("tap_y2", parseFloatSafe(etWifiY2.getText().toString(), 2875f));
        editor.putLong("wifi_delay", parseLongSafe(etWifiDelay.getText().toString(), 6000L));
        editor.putBoolean("en_bt", enBt);
        editor.putFloat("bt_tap_x", parseFloatSafe(etBtX1.getText().toString(), 1450f));
        editor.putFloat("bt_tap_y", parseFloatSafe(etBtY1.getText().toString(), 450f));
        editor.putFloat("bt_tap_x2", parseFloatSafe(etBtX2.getText().toString(), -1f));
        editor.putFloat("bt_tap_y2", parseFloatSafe(etBtY2.getText().toString(), -1f));
        editor.putLong("bt_delay", parseLongSafe(etBtDelay.getText().toString(), 12000L));
        editor.putBoolean("en_loc", enLoc);
        editor.putFloat("loc_tap_x", parseFloatSafe(etLocX.getText().toString(), 1450f));
        editor.putFloat("loc_tap_y", parseFloatSafe(etLocY.getText().toString(), 450f));
        editor.putLong("loc_delay", parseLongSafe(etLocDelay.getText().toString(), 15000L));
        editor.putBoolean("en_app", enApp);
        String pkg = etTargetPkg.getText().toString().trim();
        editor.putString("target_app_pkg", pkg.isEmpty() ? "com.google.android.apps.adm" : pkg);
        editor.putLong("app_delay", parseLongSafe(etAppDelay.getText().toString(), 18000L));
        JSONArray arr = new JSONArray();
        for (JSONObject obj : customActions) arr.put(obj);
        editor.putString("custom_actions_json", arr.toString());
        editor.apply();
    }

    private void launchCoordinateCapture(String target) {
        saveSettings();
        activeCaptureTarget = target;
        Intent intent = new Intent(this, CoordinateCaptureActivity.class);
        intent.putExtra(CoordinateCaptureActivity.EXTRA_TARGET, target);
        startActivityForResult(intent, REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAPTURE && resultCode == RESULT_OK && data != null) {
            String target = data.getStringExtra(CoordinateCaptureActivity.EXTRA_TARGET);
            if (target == null) target = activeCaptureTarget;
            float x = data.getFloatExtra(CoordinateCaptureActivity.EXTRA_CAPTURED_X, 0f);
            float y = data.getFloatExtra(CoordinateCaptureActivity.EXTRA_CAPTURED_Y, 0f);
            switch (target) {
                case "data": etDataX1.setText(formatFloat(x)); etDataY1.setText(formatFloat(y)); break;
                case "bt": etBtX1.setText(formatFloat(x)); etBtY1.setText(formatFloat(y)); break;
                case "loc": etLocX.setText(formatFloat(x)); etLocY.setText(formatFloat(y)); break;
                case "wifi":
                default: etWifiX1.setText(formatFloat(x)); etWifiY1.setText(formatFloat(y)); break;
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshPermissionsChecklist();
        if (requestCode == REQ_PERMISSIONS
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "RECEIVE_SMS permission is required for SMS triggers", Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout moduleHeader(String titleText, Button statusBtn, String pickLabel, String captureTarget) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(titleText);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(16f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(statusBtn);
        col.addView(top);
        col.addView(spacer(8));
        Button btnPick = createActionButton(pickLabel, COLOR_BLUE);
        btnPick.setOnClickListener(v -> launchCoordinateCapture(captureTarget));
        col.addView(btnPick);
        col.addView(spacer(8));
        return col;
    }

    private View fourInputRow(String l1, EditText e1, String l2, EditText e2, String l3, EditText e3, String l4, EditText e4) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(labeledBox(l1, e1, 78));
        row.addView(horizontalGap(6));
        row.addView(labeledBox(l2, e2, 78));
        row.addView(horizontalGap(6));
        row.addView(labeledBox(l3, e3, 78));
        row.addView(horizontalGap(6));
        row.addView(labeledBox(l4, e4, 78));
        hsv.addView(row);
        return hsv;
    }

    private View twoInputRow(String l1, EditText e1, String l2, EditText e2) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(8);
        row.addView(labeledBox(l1, e1, 0), lp1);
        row.addView(labeledBox(l2, e2, 0), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private LinearLayout labeledBox(String label, EditText input, int fixedWidthDp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView tv = sectionLabel(label);
        tv.setPadding(0, 0, 0, dp(3));
        box.addView(tv);
        box.addView(input, new LinearLayout.LayoutParams(
                fixedWidthDp > 0 ? dp(fixedWidthDp) : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(COLOR_CARD);
        gd.setStroke(dp(1), COLOR_BORDER);
        gd.setCornerRadius(dp(14));
        card.setBackground(gd);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        return card;
    }

    private EditText createInput(String hint, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(COLOR_MUTED);
        et.setTextColor(COLOR_TEXT);
        et.setTextSize(14f);
        et.setInputType(inputType);
        et.setSingleLine(true);
        et.setBackground(inputDrawable());
        et.setPadding(dp(10), dp(10), dp(10), dp(10));
        return et;
    }

    private Button createActionButton(String text, int bgColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(COLOR_TEXT);
        btn.setTextSize(13f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setAllCaps(false);
        btn.setBackground(pillDrawable(bgColor, 10));
        btn.setPadding(dp(14), dp(10), dp(14), dp(10));
        return btn;
    }

    private Button createStatusButton(boolean enabled) {
        Button btn = new Button(this);
        btn.setTextSize(12f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setAllCaps(false);
        btn.setMinimumHeight(0);
        btn.setMinWidth(0);
        btn.setPadding(dp(12), dp(6), dp(12), dp(6));
        updateStatusButton(btn, enabled);
        return btn;
    }

    private void updateStatusButton(Button btn, boolean enabled) {
        btn.setText(enabled ? "Status: ON" : "Status: OFF");
        btn.setTextColor(COLOR_TEXT);
        btn.setBackground(pillDrawable(enabled ? COLOR_GREEN : COLOR_RED, 8));
    }

    private Button createCompactButton(String text, int bgColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(COLOR_TEXT);
        btn.setTextSize(12f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setAllCaps(false);
        btn.setMinimumHeight(0);
        btn.setMinWidth(0);
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        btn.setBackground(pillDrawable(bgColor, 8));
        return btn;
    }

    private View spacedBtn(Button btn, int rightMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(rightMarginDp);
        btn.setLayoutParams(lp);
        return btn;
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_MUTED);
        tv.setTextSize(12f);
        tv.setPadding(0, 0, 0, dp(4));
        return tv;
    }

    private View spacer(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return v;
    }

    private View horizontalGap(int widthDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    private GradientDrawable inputDrawable() {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(COLOR_INPUT);
        gd.setStroke(dp(1), COLOR_BORDER);
        gd.setCornerRadius(dp(9));
        return gd;
    }

    private GradientDrawable pillDrawable(int color, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String formatFloat(float f) {
        return f == Math.round(f) ? String.valueOf((int) f) : String.valueOf(f);
    }

    private float parseFloatSafe(String s, float fallback) {
        if (s == null || s.trim().isEmpty()) return fallback;
        try { return Float.parseFloat(s.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    private long parseLongSafe(String s, long fallback) {
        if (s == null || s.trim().isEmpty()) return fallback;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return fallback; }
    }
}
