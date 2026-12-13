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
    private static final int COLOR_AMBER = Color.parseColor("#F59E0B");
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
    private Button btnAddTap, btnAddSwipe, btnCancelEdit;
    private TextView tvEditBanner;
    private int editingActionIndex = -1;

    private boolean use3sGap;
    private String activeCaptureTarget = "wifi";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE);
        loadStateFromPrefs();
        buildUi();
        showFirstLaunchPermissionGuide();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionsChecklist();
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.BLUETOOTH_SCAN);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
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
        Set<String> saved = prefs.getStringSet(SmsReceiver.KEY_ALLOWED_NUMBERS, new LinkedHashSet<>());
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
            JSONArray arr = new JSONArray(prefs.getString("custom_actions_json", "[]"));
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
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Permissions & System Access");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        permissionsStatusContainer = new LinearLayout(this);
        permissionsStatusContainer.setOrientation(LinearLayout.VERTICAL);
        permissionsStatusContainer.setPadding(0, dp(8), 0, 0);

        Button btnCollapse = createCollapseButton(permissionsStatusContainer, true);
        header.addView(btnCollapse);
        card.addView(header);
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
        LinearLayout numbersBody = new LinearLayout(this);
        numbersBody.setOrientation(LinearLayout.VERTICAL);

        LinearLayout numHeader = new LinearLayout(this);
        numHeader.setOrientation(LinearLayout.HORIZONTAL);
        numHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView numTitle = new TextView(this);
        numTitle.setText("Trusted Phone Numbers (Auto +213)");
        numTitle.setTextColor(COLOR_TEXT);
        numTitle.setTextSize(14f);
        numTitle.setTypeface(Typeface.DEFAULT_BOLD);
        numHeader.addView(numTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        numHeader.addView(createCollapseButton(numbersBody, true));
        card.addView(numHeader);

        numbersBody.addView(spacer(8));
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
        numbersBody.addView(addRow);

        numbersListContainer = new LinearLayout(this);
        numbersListContainer.setOrientation(LinearLayout.VERTICAL);
        numbersListContainer.setPadding(0, dp(8), 0, dp(4));
        numbersBody.addView(numbersListContainer);
        refreshNumbersList();

        numbersBody.addView(sectionLabel("Comma-Separated Numbers"));
        etCommaNumbers = createInput("Enter numbers separated by commas", InputType.TYPE_CLASS_TEXT);
        syncCommaFieldFromList();
        numbersBody.addView(etCommaNumbers);

        numbersBody.addView(spacer(8));
        numbersBody.addView(sectionLabel("Device Label"));
        etDeviceLabel = createInput("Device name", InputType.TYPE_CLASS_TEXT);
        etDeviceLabel.setText(prefs.getString("device_label", ""));
        numbersBody.addView(etDeviceLabel);

        card.addView(numbersBody);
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
