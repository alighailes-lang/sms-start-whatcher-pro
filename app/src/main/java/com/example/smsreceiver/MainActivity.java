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

import rikka.shizuku.Shizuku;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERMISSIONS = 101;
    private static final int REQ_CAPTURE = 102;
    private static final int REQ_SHIZUKU = 103;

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
    private TextView tvDeviceOwnerStatus;
    private Button btnRemoveDeviceOwner;
    private TextView tvProvisioningHint;

    private final Shizuku.OnRequestPermissionResultListener shizukuPermissionListener =
            (requestCode, grantResult) -> refreshPermissionsChecklist();
    private final Shizuku.OnBinderReceivedListener shizukuBinderReceivedListener =
            () -> refreshPermissionsChecklist();
    private final Shizuku.OnBinderDeadListener shizukuBinderDeadListener =
            () -> refreshPermissionsChecklist();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, MODE_PRIVATE);
        loadStateFromPrefs();
        buildUi();
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener);
        Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener);
        Shizuku.addBinderDeadListener(shizukuBinderDeadListener);
        showFirstLaunchPermissionGuide();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener);
        Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener);
        Shizuku.removeBinderDeadListener(shizukuBinderDeadListener);
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionsChecklist();
        refreshDeviceOwnerUi();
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
                        + "2. Location & Background Location\n"
                        + "3. Bluetooth Connect & Scan\n"
                        + "4. Notifications\n"
                        + "5. Accessibility Service & Display Over Other Apps\n"
                        + "6. Ignore Battery Optimizations")
                .setCancelable(false)
                .setPositiveButton("Grant All Permissions", (d, w) -> requestAllRuntimePermissions())
                .setNegativeButton("Later", null)
                .show();
    }

    private void requestAllRuntimePermissions() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.RECEIVE_SMS);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.SEND_SMS);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.BLUETOOTH_SCAN);
        }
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
        root.addView(buildDeviceOwnerCard());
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

        header.addView(createCollapseButton(permissionsStatusContainer, true));
        card.addView(header);
        card.addView(permissionsStatusContainer);
        refreshPermissionsChecklist();
        return card;
    }

    private void refreshPermissionsChecklist() {
        if (permissionsStatusContainer == null) return;
        permissionsStatusContainer.removeAllViews();
        boolean smsOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean smsSendOk = ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean locOk = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean btOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        boolean btScanOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        boolean notifOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean bgLocOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;

        permissionsStatusContainer.addView(permissionRow("Receive SMS", smsOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Send SMS Replies", smsSendOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Location Access", locOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Background Location", bgLocOk, () -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                safeOpenSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }));
        permissionsStatusContainer.addView(permissionRow("Bluetooth Connect", btOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Bluetooth Scan", btScanOk, this::requestAllRuntimePermissions));
        permissionsStatusContainer.addView(permissionRow("Notifications", notifOk, this::requestAllRuntimePermissions));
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
        permissionsStatusContainer.addView(permissionRow("Shizuku Shell Access (Optional)", ShizukuHelper.isAvailable(), () -> {
            if (!ShizukuHelper.isBinderAvailable()) {
                Toast.makeText(this, "Shizuku is not running. Install and start Shizuku first.", Toast.LENGTH_LONG).show();
                return;
            }
            if (ShizukuHelper.isAvailable()) {
                Toast.makeText(this, "Shizuku permission already granted", Toast.LENGTH_SHORT).show();
                return;
            }
            ShizukuHelper.requestPermission(REQ_SHIZUKU);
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

    private View buildDeviceOwnerCard() {
        LinearLayout card = createCard();
        TextView title = new TextView(this);
        title.setText("Device Owner Management");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        tvDeviceOwnerStatus = new TextView(this);
        tvDeviceOwnerStatus.setTextColor(COLOR_TEXT);
        tvDeviceOwnerStatus.setTextSize(13f);
        tvDeviceOwnerStatus.setPadding(0, dp(8), 0, dp(8));
        card.addView(tvDeviceOwnerStatus);

        btnRemoveDeviceOwner = createActionButton("Remove Device Owner", COLOR_RED);
        btnRemoveDeviceOwner.setOnClickListener(v -> confirmClearDeviceOwner());
        card.addView(btnRemoveDeviceOwner);

        tvProvisioningHint = new TextView(this);
        tvProvisioningHint.setTextColor(COLOR_MUTED);
        tvProvisioningHint.setTextSize(11f);
        tvProvisioningHint.setTypeface(Typeface.MONOSPACE);
        tvProvisioningHint.setTextIsSelectable(true);
        tvProvisioningHint.setPadding(0, dp(8), 0, 0);
        card.addView(tvProvisioningHint);

        refreshDeviceOwnerUi();
        return card;
    }

    private void refreshDeviceOwnerUi() {
        if (tvDeviceOwnerStatus == null) return;
        boolean isOwner = DeviceOwnerHelper.isDeviceOwner(this);
        tvDeviceOwnerStatus.setText("Status: " + DeviceOwnerHelper.getDeviceOwnerStatus(this));
        btnRemoveDeviceOwner.setEnabled(isOwner);
        btnRemoveDeviceOwner.setAlpha(isOwner ? 1f : 0.4f);
        if (isOwner) {
            tvProvisioningHint.setVisibility(View.GONE);
        } else {
            tvProvisioningHint.setVisibility(View.VISIBLE);
            tvProvisioningHint.setText("Provision with ADB:\nadb shell dpm set-device-owner "
                    + DeviceOwnerHelper.getAdminComponent(this).flattenToString());
        }
    }

    private void confirmClearDeviceOwner() {
        if (!DeviceOwnerHelper.isDeviceOwner(this)) {
            refreshDeviceOwnerUi();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Remove Device Owner")
                .setMessage("This will clear Device Owner status and deactivate the admin receiver. Continue?")
                .setPositiveButton("Remove", (dialog, which) -> {
                    String result = DeviceOwnerHelper.clearDeviceOwner(this);
                    Toast.makeText(this, result, Toast.LENGTH_LONG).show();
                    refreshDeviceOwnerUi();
                })
                .setNegativeButton("Cancel", null)
                .show();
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

    private View buildDataCard() {
        LinearLayout card = createCard();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        btnToggleData = createStatusButton(enData);
        btnToggleData.setOnClickListener(v -> {
            enData = !enData;
            updateStatusButton(btnToggleData, enData);
        });
        card.addView(collapsibleModuleHeader("1. Mobile Data", btnToggleData, body));

        Button btnPick = createActionButton("Pick Data Tap", COLOR_BLUE);
        btnPick.setOnClickListener(v -> launchCoordinateCapture("data"));
        body.addView(btnPick);
        Button btnPick2 = createActionButton("Pick Data Tap 2 (X2/Y2)", COLOR_BLUE);
        btnPick2.setOnClickListener(v -> launchCoordinateCapture("data2"));
        body.addView(btnPick2);
        body.addView(spacer(8));

        etDataX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDataY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        setFloatText(etDataX1, prefs.getFloat("data_tap_x", -1f));
        setFloatText(etDataY1, prefs.getFloat("data_tap_y", -1f));
        setFloatText(etDataX2, prefs.getFloat("data_tap_x2", -1f));
        setFloatText(etDataY2, prefs.getFloat("data_tap_y2", -1f));

        body.addView(fourInputRow("X1", etDataX1, "Y1", etDataY1, "X2", etDataX2, "Y2", etDataY2));
        body.addView(spacer(8));
        body.addView(sectionLabel("Data Delay (ms)"));
        etDataDelay = createInput("Delay ms", InputType.TYPE_CLASS_NUMBER);
        setLongText(etDataDelay, prefs.getLong("data_delay", -1L));
        body.addView(etDataDelay);
        card.addView(body);
        return card;
    }

    private View buildWifiCard() {
        LinearLayout card = createCard();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        btnToggleWifi = createStatusButton(enWifi);
        btnToggleWifi.setOnClickListener(v -> {
            enWifi = !enWifi;
            updateStatusButton(btnToggleWifi, enWifi);
        });
        card.addView(collapsibleModuleHeader("2. Wi-Fi", btnToggleWifi, body));

        Button btnPick = createActionButton("Pick Wi-Fi Tap", COLOR_BLUE);
        btnPick.setOnClickListener(v -> launchCoordinateCapture("wifi"));
        body.addView(btnPick);
        Button btnPick2 = createActionButton("Pick Wi-Fi Tap 2 (X2/Y2)", COLOR_BLUE);
        btnPick2.setOnClickListener(v -> launchCoordinateCapture("wifi2"));
        body.addView(btnPick2);
        body.addView(spacer(8));

        etWifiX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etWifiY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        setFloatText(etWifiX1, prefs.getFloat("tap_x", -1f));
        setFloatText(etWifiY1, prefs.getFloat("tap_y", -1f));
        setFloatText(etWifiX2, prefs.getFloat("tap_x2", -1f));
        setFloatText(etWifiY2, prefs.getFloat("tap_y2", -1f));

        body.addView(fourInputRow("X1", etWifiX1, "Y1", etWifiY1, "X2", etWifiX2, "Y2", etWifiY2));
        body.addView(spacer(8));
        body.addView(sectionLabel("Wi-Fi Delay (ms)"));
        etWifiDelay = createInput("Delay ms", InputType.TYPE_CLASS_NUMBER);
        setLongText(etWifiDelay, prefs.getLong("wifi_delay", -1L));
        body.addView(etWifiDelay);
        card.addView(body);
        return card;
    }

    private View buildBluetoothCard() {
        LinearLayout card = createCard();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        btnToggleBt = createStatusButton(enBt);
        btnToggleBt.setOnClickListener(v -> {
            enBt = !enBt;
            updateStatusButton(btnToggleBt, enBt);
        });
        card.addView(collapsibleModuleHeader("3. Bluetooth", btnToggleBt, body));

        Button btnPick = createActionButton("Pick BT Tap", COLOR_BLUE);
        btnPick.setOnClickListener(v -> launchCoordinateCapture("bt"));
        body.addView(btnPick);
        Button btnPick2 = createActionButton("Pick BT Tap 2 (X2/Y2)", COLOR_BLUE);
        btnPick2.setOnClickListener(v -> launchCoordinateCapture("bt2"));
        body.addView(btnPick2);
        body.addView(spacer(8));

        etBtX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etBtY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        setFloatText(etBtX1, prefs.getFloat("bt_tap_x", -1f));
        setFloatText(etBtY1, prefs.getFloat("bt_tap_y", -1f));
        setFloatText(etBtX2, prefs.getFloat("bt_tap_x2", -1f));
        setFloatText(etBtY2, prefs.getFloat("bt_tap_y2", -1f));

        body.addView(fourInputRow("X1", etBtX1, "Y1", etBtY1, "X2", etBtX2, "Y2", etBtY2));
        body.addView(spacer(8));
        body.addView(sectionLabel("Bluetooth Delay (ms)"));
        etBtDelay = createInput("Delay ms", InputType.TYPE_CLASS_NUMBER);
        setLongText(etBtDelay, prefs.getLong("bt_delay", -1L));
        body.addView(etBtDelay);
        card.addView(body);
        return card;
    }

    private View buildLocationAndAppCard() {
        LinearLayout card = createCard();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        btnToggleLoc = createStatusButton(enLoc);
        btnToggleLoc.setOnClickListener(v -> {
            enLoc = !enLoc;
            updateStatusButton(btnToggleLoc, enLoc);
        });
        card.addView(collapsibleModuleHeader("4. Location & App", btnToggleLoc, body));

        Button btnPick = createActionButton("Pick Location Tap", COLOR_BLUE);
        btnPick.setOnClickListener(v -> launchCoordinateCapture("loc"));
        body.addView(btnPick);
        body.addView(spacer(8));

        etLocX = createInput("Loc X", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etLocY = createInput("Loc Y", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        setFloatText(etLocX, prefs.getFloat("loc_tap_x", -1f));
        setFloatText(etLocY, prefs.getFloat("loc_tap_y", -1f));
        body.addView(twoInputRow("Loc X", etLocX, "Loc Y", etLocY));

        body.addView(spacer(8));
        body.addView(sectionLabel("Location Delay (ms)"));
        etLocDelay = createInput("Delay ms", InputType.TYPE_CLASS_NUMBER);
        setLongText(etLocDelay, prefs.getLong("loc_delay", -1L));
        body.addView(etLocDelay);

        body.addView(spacer(14));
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
        body.addView(appHeader);

        body.addView(spacer(8));
        body.addView(sectionLabel("Target package"));
        etTargetPkg = createInput("e.g. com.google.android.apps.adm", InputType.TYPE_CLASS_TEXT);
        etTargetPkg.setText(prefs.getString("target_app_pkg", ""));
        body.addView(etTargetPkg);

        body.addView(spacer(8));
        body.addView(sectionLabel("App Launch Delay (ms)"));
        etAppDelay = createInput("Delay ms", InputType.TYPE_CLASS_NUMBER);
        setLongText(etAppDelay, prefs.getLong("app_delay", -1L));
        body.addView(etAppDelay);
        card.addView(body);
        return card;
    }

    private View buildCustomActionsCard() {
        LinearLayout card = createCard();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("5. Custom Actions");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(createCollapseButton(body, true));
        card.addView(header);

        customActionsContainer = new LinearLayout(this);
        customActionsContainer.setOrientation(LinearLayout.VERTICAL);
        customActionsContainer.setPadding(0, dp(10), 0, dp(8));
        body.addView(customActionsContainer);
        refreshCustomActionsList();

        tvEditBanner = new TextView(this);
        tvEditBanner.setTextColor(COLOR_AMBER);
        tvEditBanner.setTextSize(13f);
        tvEditBanner.setTypeface(Typeface.DEFAULT_BOLD);
        tvEditBanner.setPadding(0, 0, 0, dp(6));
        tvEditBanner.setVisibility(View.GONE);
        body.addView(tvEditBanner);

        body.addView(sectionLabel("Condition"));
        spActionCond = new Spinner(this);
        spActionCond.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CONDITIONS));
        spActionCond.setBackground(inputDrawable());
        spActionCond.setPadding(dp(10), dp(8), dp(10), dp(8));
        body.addView(spActionCond);

        body.addView(spacer(8));
        etActX1 = createInput("X1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etActY1 = createInput("Y1", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etActX2 = createInput("X2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etActY2 = createInput("Y2", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        body.addView(fourInputRow("X1", etActX1, "Y1", etActY1, "X2", etActX2, "Y2", etActY2));

        body.addView(spacer(8));
        etActRepeat = createInput("1", InputType.TYPE_CLASS_NUMBER);
        etActDelay = createInput("ms", InputType.TYPE_CLASS_NUMBER);
        body.addView(twoInputRow("Repeat (1-20)", etActRepeat, "Delay ms", etActDelay));

        body.addView(spacer(10));
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnAddTap = createActionButton("+ Add Tap", COLOR_BLUE);
        btnAddSwipe = createActionButton("+ Add Swipe", COLOR_PURPLE);
        Button btnClearAll = createActionButton("Clear All", COLOR_RED);

        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = dp(6);
        btnAddTap.setOnClickListener(v -> saveOrAddCustomAction("tap"));
        btnRow.addView(btnAddTap, b1);

        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2.rightMargin = dp(6);
        btnAddSwipe.setOnClickListener(v -> saveOrAddCustomAction("swipe"));
        btnRow.addView(btnAddSwipe, b2);

        btnClearAll.setOnClickListener(v -> {
            customActions.clear();
            cancelEditingAction();
            refreshCustomActionsList();
        });
        btnRow.addView(btnClearAll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(btnRow);

        btnCancelEdit = createActionButton("Cancel Edit", COLOR_MUTED);
        btnCancelEdit.setVisibility(View.GONE);
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.topMargin = dp(6);
        btnCancelEdit.setOnClickListener(v -> cancelEditingAction());
        body.addView(btnCancelEdit, cancelLp);

        card.addView(body);
        return card;
    }

    private void startEditingAction(int index) {
        if (index < 0 || index >= customActions.size()) return;
        JSONObject item = customActions.get(index);
        editingActionIndex = index;

        String cond = item.optString("cond", "always");
        for (int i = 0; i < CONDITIONS.length; i++) {
            if (CONDITIONS[i].equals(cond)) {
                spActionCond.setSelection(i);
                break;
            }
        }
        setFloatText(etActX1, (float) item.optDouble("x1", -1.0));
        setFloatText(etActY1, (float) item.optDouble("y1", -1.0));
        setFloatText(etActX2, (float) item.optDouble("x2", -1.0));
        setFloatText(etActY2, (float) item.optDouble("y2", -1.0));
        etActRepeat.setText(String.valueOf(item.optInt("repeat", 1)));
        etActDelay.setText(String.valueOf(item.optLong("delay", 0L)));

        tvEditBanner.setText("Editing Action #" + (index + 1));
        tvEditBanner.setVisibility(View.VISIBLE);
        btnAddTap.setText("Save Tap");
        btnAddSwipe.setText("Save Swipe");
        btnCancelEdit.setVisibility(View.VISIBLE);
    }

    private void cancelEditingAction() {
        editingActionIndex = -1;
        tvEditBanner.setVisibility(View.GONE);
        btnAddTap.setText("+ Add Tap");
        btnAddSwipe.setText("+ Add Swipe");
        btnCancelEdit.setVisibility(View.GONE);
        etActX1.setText("");
        etActY1.setText("");
        etActX2.setText("");
        etActY2.setText("");
        etActRepeat.setText("");
        etActDelay.setText("");
    }

    private void saveOrAddCustomAction(String type) {
        try {
            boolean isEditing = editingActionIndex >= 0 && editingActionIndex < customActions.size();
            JSONObject obj = isEditing ? customActions.get(editingActionIndex) : new JSONObject();
            obj.put("type", type);
            if (!isEditing) obj.put("enabled", true);
            obj.put("cond", CONDITIONS[spActionCond.getSelectedItemPosition()]);
            obj.put("x1", parseFloatSafe(etActX1.getText().toString(), -1f));
            obj.put("y1", parseFloatSafe(etActY1.getText().toString(), -1f));
            obj.put("x2", parseFloatSafe(etActX2.getText().toString(), -1f));
            obj.put("y2", parseFloatSafe(etActY2.getText().toString(), -1f));
            obj.put("repeat", Math.max(1, Math.min(20, (int) parseLongSafe(etActRepeat.getText().toString(), 1L))));
            obj.put("delay", Math.max(0L, parseLongSafe(etActDelay.getText().toString(), 0L)));

            if (!isEditing) {
                customActions.add(obj);
            } else {
                Toast.makeText(this, "Updated Action #" + (editingActionIndex + 1), Toast.LENGTH_SHORT).show();
            }
            cancelEditingAction();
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
            int x1 = (int) item.optDouble("x1", -1), y1 = (int) item.optDouble("y1", -1);
            int x2 = (int) item.optDouble("x2", -1), y2 = (int) item.optDouble("y2", -1);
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
            Button btnEdit = createCompactButton("✎", COLOR_AMBER);
            btnEdit.setOnClickListener(v -> startEditingAction(index));

            Button btnUp = createCompactButton("↑", COLOR_BLUE);
            btnUp.setOnClickListener(v -> {
                if (index > 0) {
                    JSONObject prev = customActions.remove(index);
                    customActions.add(index - 1, prev);
                    cancelEditingAction();
                    refreshCustomActionsList();
                }
            });
            Button btnDown = createCompactButton("↓", COLOR_BLUE);
            btnDown.setOnClickListener(v -> {
                if (index < customActions.size() - 1) {
                    JSONObject curr = customActions.remove(index);
                    customActions.add(index + 1, curr);
                    cancelEditingAction();
                    refreshCustomActionsList();
                }
            });
            Button btnDel = createCompactButton("✕", COLOR_RED);
            btnDel.setOnClickListener(v -> {
                customActions.remove(index);
                cancelEditingAction();
                refreshCustomActionsList();
            });

            ctrlRow.addView(spacedBtn(btnEn, 6));
            ctrlRow.addView(spacedBtn(btnEdit, 6));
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

        Button btnBattery = createActionButton("Ignore Battery Optimizations", COLOR_AMBER);
        btnBattery.setOnClickListener(v -> {
            if (isBatteryOptimizationIgnored()) {
                Toast.makeText(this, "Already ignoring battery optimizations", Toast.LENGTH_SHORT).show();
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                safeOpenSettings(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        card.addView(btnBattery);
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
        editor.putFloat("data_tap_x", parseFloatSafe(etDataX1.getText().toString(), -1f));
        editor.putFloat("data_tap_y", parseFloatSafe(etDataY1.getText().toString(), -1f));
        editor.putFloat("data_tap_x2", parseFloatSafe(etDataX2.getText().toString(), -1f));
        editor.putFloat("data_tap_y2", parseFloatSafe(etDataY2.getText().toString(), -1f));
        editor.putLong("data_delay", parseLongSafe(etDataDelay.getText().toString(), -1L));
        editor.putBoolean("en_wifi", enWifi);
        editor.putFloat("tap_x", parseFloatSafe(etWifiX1.getText().toString(), -1f));
        editor.putFloat("tap_y", parseFloatSafe(etWifiY1.getText().toString(), -1f));
        editor.putFloat("tap_x2", parseFloatSafe(etWifiX2.getText().toString(), -1f));
        editor.putFloat("tap_y2", parseFloatSafe(etWifiY2.getText().toString(), -1f));
        editor.putLong("wifi_delay", parseLongSafe(etWifiDelay.getText().toString(), -1L));
        editor.putBoolean("en_bt", enBt);
        editor.putFloat("bt_tap_x", parseFloatSafe(etBtX1.getText().toString(), -1f));
        editor.putFloat("bt_tap_y", parseFloatSafe(etBtY1.getText().toString(), -1f));
        editor.putFloat("bt_tap_x2", parseFloatSafe(etBtX2.getText().toString(), -1f));
        editor.putFloat("bt_tap_y2", parseFloatSafe(etBtY2.getText().toString(), -1f));
        editor.putLong("bt_delay", parseLongSafe(etBtDelay.getText().toString(), -1L));
        editor.putBoolean("en_loc", enLoc);
        editor.putFloat("loc_tap_x", parseFloatSafe(etLocX.getText().toString(), -1f));
        editor.putFloat("loc_tap_y", parseFloatSafe(etLocY.getText().toString(), -1f));
        editor.putLong("loc_delay", parseLongSafe(etLocDelay.getText().toString(), -1L));
        editor.putBoolean("en_app", enApp);
        editor.putString("target_app_pkg", etTargetPkg.getText().toString().trim());
        editor.putLong("app_delay", parseLongSafe(etAppDelay.getText().toString(), -1L));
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
                case "data2": etDataX2.setText(formatFloat(x)); etDataY2.setText(formatFloat(y)); break;
                case "bt": etBtX1.setText(formatFloat(x)); etBtY1.setText(formatFloat(y)); break;
                case "bt2": etBtX2.setText(formatFloat(x)); etBtY2.setText(formatFloat(y)); break;
                case "loc": etLocX.setText(formatFloat(x)); etLocY.setText(formatFloat(y)); break;
                case "wifi2": etWifiX2.setText(formatFloat(x)); etWifiY2.setText(formatFloat(y)); break;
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

    private LinearLayout collapsibleModuleHeader(String titleText, Button statusBtn, View bodyToToggle) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(titleText);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(16f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(spacedBtn(statusBtn, 6));
        top.addView(createCollapseButton(bodyToToggle, true));
        return top;
    }

    private Button createCollapseButton(View target, boolean initiallyExpanded) {
        target.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        Button btn = createCompactButton(initiallyExpanded ? "Hide" : "Show", COLOR_INPUT);
        btn.setOnClickListener(v -> {
            boolean show = target.getVisibility() != View.VISIBLE;
            target.setVisibility(show ? View.VISIBLE : View.GONE);
            btn.setText(show ? "Hide" : "Show");
        });
        return btn;
    }

    private void setFloatText(EditText et, float val) {
        et.setText(val >= 0f ? formatFloat(val) : "");
    }

    private void setLongText(EditText et, long val) {
        et.setText(val >= 0L ? String.valueOf(val) : "");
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
