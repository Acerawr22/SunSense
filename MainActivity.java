
package com.example.sunsense;

import android.Manifest;
import android.app.Dialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telephony.SmsManager;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.sunsense.bluetooth.SunSenseBluetooth;
import com.example.sunsense.bluetooth.SunSenseConnection;
import com.example.sunsense.network.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.io.IOException;


import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "SunSenseUpload";
    private static final long UPLOAD_INTERVAL = 30_000L;

    private static final String SUNSCREEN_CHANNEL_ID =
            "sunsense_sunscreen_channel";

    private static final int SUNSCREEN_NOTIFICATION_ID = 2001;
    private static final long SUNSCREEN_DURATION = 60_000L;

    private static final String SUNSCREEN_TIMER_PREFS =
            "SunSenseSunscreenTimer";

    private static final String KEY_SUNSCREEN_END_TIME =
            "sunscreen_end_time";

    private static final String SETTINGS_PREFS = "SunSenseSettings";
    private static final String KEY_EMERGENCY_CONTACTS = "emergency_contacts";
    private static final String KEY_LAST_SMS_EVENT = "last_sms_event_key";

    private static final long EMERGENCY_RESPONSE_DURATION = 45_000L;

    private static final long LOCATION_TIMEOUT = 12_000L;
    private static final long MAX_CACHED_LOCATION_AGE = 5 * 60 * 1000L;

    private static final int COLOR_BACKGROUND = Color.rgb(25, 25, 38);
    private static final int COLOR_PANEL = Color.rgb(36, 36, 53);
    private static final int COLOR_PURPLE = Color.rgb(183, 160, 255);
    private static final int COLOR_MUTED = Color.rgb(166, 166, 181);
    private static final int COLOR_RED = Color.rgb(255, 105, 115);
    private static final int COLOR_SOFT_RED = Color.rgb(82, 42, 55);

    private SunSenseBluetooth bluetoothScanner;
    private SunSenseConnection bluetoothConnection;
    private ApiClient apiClient;

    private String authToken;
    private boolean deviceConnected = false;

    private Boolean pendingSunscreenReminderState = null;
    private long lastUploadTime = 0;

    private double highestUV = 0;
    private double highestHeat = 0;

    private JSONObject latestSensorData;
    private JSONObject latestSunscreenEvent;
    private JSONObject pendingEmergencySmsEvent;

    private ActivityResultLauncher<String[]> permissionLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;
    private ActivityResultLauncher<String> smsPermissionLauncher;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;

    private HomeFragment homeFragment;

    private View navHome;
    private View navAnalytics;
    private View navReports;
    private View navSaferTimes;
    private View navSettings;

    private int selectedNavigation = 0;

    // Emergency dialogs and countdown.
    private Dialog emergencyDialog;
    private Dialog confirmedEmergencyDialog;

    private boolean emergencyPromptShowing = false;
    private boolean emergencyDialogIsTest = false;
    private boolean emergencyCountdownFinished = false;

    private long emergencyPromptEndTime = 0L;

    private final Handler emergencyHandler =
            new Handler(Looper.getMainLooper());

    private Runnable emergencyCountdownRunnable;

    private EmergencyCountdownView emergencyCountdownView;
    private TextView emergencyCountdownText;
    private TextView emergencyCountdownStatus;
    private TextView emergencyDialogTitle;
    private Button emergencyAcknowledgeButton;

    // Prevent duplicate SMS events.
    private String lastEmergencySmsFingerprint = "";
    private long lastEmergencySmsFingerprintTime = 0L;

    // Android-only sunscreen timer.
    private final Handler sunscreenHandler =
            new Handler(Looper.getMainLooper());

    private long sunscreenEndTimeMillis = 0L;
    private boolean sunscreenTimerRunning = false;
    private Runnable sunscreenTimerRunnable;

    // Emergency location retrieval.
    private LocationManager locationManager;
    private Location bestEmergencyLocation;
    private LocationListener emergencyLocationListener;
    private JSONObject pendingLocationEmergencyEvent;

    private boolean locationLookupFinished = false;

    private final Handler locationHandler =
            new Handler(Looper.getMainLooper());

    private Runnable locationTimeoutRunnable;

    public JSONObject getLatestSunscreenEvent() {
        return latestSunscreenEvent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        apiClient = new ApiClient();

        SharedPreferences preferences =
                getSharedPreferences("SunSenseSession", MODE_PRIVATE);

        authToken = preferences.getString("auth_token", null);

        if (authToken == null || authToken.isEmpty()) {
            Log.e(TAG, "No authentication token found.");
        }

        bluetoothScanner = new SunSenseBluetooth(this);
        bluetoothConnection = new SunSenseConnection(this);

        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean granted = true;

                    for (Boolean value : result.values()) {
                        if (!value) {
                            granted = false;
                            break;
                        }
                    }

                    if (granted) {
                        startScanning();
                    } else {
                        updateConnectionStatus(
                                "Permission denied",
                                "Bluetooth permissions are required.",
                                false
                        );
                    }
                }
        );

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        Log.d(TAG, "Notification permission granted.");
                    } else {
                        Log.w(TAG, "Notification permission denied.");
                    }
                }
        );

        smsPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted && pendingEmergencySmsEvent != null) {
                        JSONObject event = pendingEmergencySmsEvent;
                        pendingEmergencySmsEvent = null;
                        requestEmergencyLocation(event);
                    } else {
                        pendingEmergencySmsEvent = null;

                        Toast.makeText(
                                this,
                                "SMS permission denied. Emergency contacts cannot receive automatic SMS messages.",
                                Toast.LENGTH_LONG
                        ).show();
                    }
                }
        );

        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean fineGranted =
                            ContextCompat.checkSelfPermission(
                                    this,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED;

                    boolean coarseGranted =
                            ContextCompat.checkSelfPermission(
                                    this,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED;

                    JSONObject event = pendingLocationEmergencyEvent;
                    pendingLocationEmergencyEvent = null;

                    if (event == null) {
                        return;
                    }

                    if (fineGranted || coarseGranted) {
                        obtainEmergencyLocation(event);
                    } else {
                        Log.w(TAG, "Location permission denied.");
                        sendEmergencySms(event, null);
                    }
                }
        );

        createNotificationChannel();
        initializeNavigation();

        if (savedInstanceState == null) {
            showFragment(0);
        } else {
            selectedNavigation = savedInstanceState.getInt(
                    "selected_navigation",
                    0
            );

            Fragment existing =
                    getSupportFragmentManager().findFragmentById(
                            R.id.fragmentContainer
                    );

            if (existing instanceof HomeFragment) {
                homeFragment = (HomeFragment) existing;
            }

            updateNavigationAppearance();
        }

        requestNotificationPermission();
        restoreSunscreenTimer();
    }

    // ---------------------------------------------------------
    // NOTIFICATION CHANNEL
    // ---------------------------------------------------------

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    SUNSCREEN_CHANNEL_ID,
                    "Sunscreen Reminders",
                    NotificationManager.IMPORTANCE_HIGH
            );

            channel.setDescription(
                    "Notifications when it is time to reapply sunscreen."
            );

            channel.enableVibration(true);

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            if (manager != null) {
                manager.createNotificationChannel(channel);
            }

            Log.d(TAG, "Sunscreen notification channel created.");
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS
                );
            }
        }
    }

    // ---------------------------------------------------------
    // SUNSCREEN NOTIFICATION
    // ---------------------------------------------------------

    private void showSunscreenNotification(JSONObject event) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "Sunscreen notification permission denied.");
                return;
            }
        }

        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            Log.w(TAG, "App notifications are disabled.");
            return;
        }

        String status = event.optString("status", "TIME_EXPIRED");

        if (!"TIME_EXPIRED".equals(status)) {
            return;
        }

        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP |
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                        PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(
                        this,
                        SUNSCREEN_CHANNEL_ID
                )
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle("Time to reapply sunscreen!")
                        .setContentText(
                                "Your SunSense sunscreen timer has expired. Please reapply sunscreen."
                        )
                        .setStyle(
                                new NotificationCompat.BigTextStyle()
                                        .bigText(
                                                "Your sunscreen reminder has expired. Reapply sunscreen to help protect your skin from UV exposure."
                                        )
                        )
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_REMINDER)
                        .setAutoCancel(true)
                        .setDefaults(NotificationCompat.DEFAULT_ALL)
                        .setContentIntent(pendingIntent);

        try {
            NotificationManagerCompat.from(this).notify(
                    SUNSCREEN_NOTIFICATION_ID,
                    builder.build()
            );

            Log.d(TAG, "SUNSCREEN NOTIFICATION DISPLAYED.");

        } catch (SecurityException e) {
            Log.e(TAG, "Unable to display sunscreen notification.", e);
        }
    }

    private void dismissSunscreenNotification() {
        NotificationManagerCompat.from(this).cancel(
                SUNSCREEN_NOTIFICATION_ID
        );
    }

    // ---------------------------------------------------------
    // ANDROID-ONLY SUNSCREEN TIMER
    // ---------------------------------------------------------

    public void startSunscreenTimer() {
        setSunscreenReminderLed(false);

        if (sunscreenTimerRunnable != null) {
            sunscreenHandler.removeCallbacks(sunscreenTimerRunnable);
        }

        sunscreenTimerRunning = true;
        sunscreenEndTimeMillis =
                System.currentTimeMillis() + SUNSCREEN_DURATION;

        getSharedPreferences(
                SUNSCREEN_TIMER_PREFS,
                MODE_PRIVATE
        ).edit()
                .putLong(KEY_SUNSCREEN_END_TIME, sunscreenEndTimeMillis)
                .apply();

        dismissSunscreenNotification();

        Log.d(TAG, "ANDROID SUNSCREEN TIMER STARTED: 60 SECONDS.");

        updateSunscreenTimerDisplay();

        sunscreenTimerRunnable = new Runnable() {
            @Override
            public void run() {
                if (!sunscreenTimerRunning) {
                    return;
                }

                long remainingMillis =
                        sunscreenEndTimeMillis - System.currentTimeMillis();

                if (remainingMillis <= 0L) {
                    finishSunscreenTimer();
                    return;
                }

                updateSunscreenTimerDisplay();
                sunscreenHandler.postDelayed(this, 1000L);
            }
        };

        sunscreenHandler.postDelayed(sunscreenTimerRunnable, 1000L);
    }

    private void restoreSunscreenTimer() {
        SharedPreferences preferences = getSharedPreferences(
                SUNSCREEN_TIMER_PREFS,
                MODE_PRIVATE
        );

        long savedEndTime = preferences.getLong(
                KEY_SUNSCREEN_END_TIME,
                0L
        );

        if (savedEndTime <= 0L) {
            return;
        }

        if (savedEndTime <= System.currentTimeMillis()) {
            sunscreenEndTimeMillis = savedEndTime;
            sunscreenTimerRunning = true;
            finishSunscreenTimer();
            return;
        }

        sunscreenEndTimeMillis = savedEndTime;
        sunscreenTimerRunning = true;

        Log.d(TAG, "Restoring active sunscreen timer.");

        updateSunscreenTimerDisplay();

        sunscreenTimerRunnable = new Runnable() {
            @Override
            public void run() {
                if (!sunscreenTimerRunning) {
                    return;
                }

                long remainingMillis =
                        sunscreenEndTimeMillis - System.currentTimeMillis();

                if (remainingMillis <= 0L) {
                    finishSunscreenTimer();
                    return;
                }

                updateSunscreenTimerDisplay();
                sunscreenHandler.postDelayed(this, 1000L);
            }
        };

        sunscreenHandler.postDelayed(sunscreenTimerRunnable, 1000L);
    }

    private void updateSunscreenTimerDisplay() {
        if (!sunscreenTimerRunning) {
            return;
        }

        long remainingMillis = Math.max(
                0L,
                sunscreenEndTimeMillis - System.currentTimeMillis()
        );

        int remainingSeconds =
                (int) Math.ceil(remainingMillis / 1000.0);

        JSONObject event = new JSONObject();

        try {
            event.put("type", "SUNSCREEN_STATUS");
            event.put("status", "RUNNING");
            event.put("remaining_seconds", remainingSeconds);
        } catch (Exception e) {
            Log.e(TAG, "Unable to create sunscreen timer event.", e);
        }

        latestSunscreenEvent = event;

        HomeFragment currentHome = getCurrentHomeFragment();

        if (currentHome != null) {
            currentHome.updateSunscreenStatus(event);
        }
    }

    private void finishSunscreenTimer() {
        if (sunscreenTimerRunnable != null) {
            sunscreenHandler.removeCallbacks(sunscreenTimerRunnable);
        }

        sunscreenTimerRunning = false;
        sunscreenEndTimeMillis = 0L;
        sunscreenTimerRunnable = null;

        getSharedPreferences(
                SUNSCREEN_TIMER_PREFS,
                MODE_PRIVATE
        ).edit()
                .remove(KEY_SUNSCREEN_END_TIME)
                .apply();

        Log.d(TAG, "ANDROID SUNSCREEN TIMER EXPIRED.");

        setSunscreenReminderLed(true);

        JSONObject event = new JSONObject();

        try {
            event.put("type", "SUNSCREEN_REMINDER");
            event.put("status", "TIME_EXPIRED");
            event.put("remaining_seconds", 0);
        } catch (Exception e) {
            Log.e(TAG, "Unable to create sunscreen reminder event.", e);
        }

        latestSunscreenEvent = event;

        HomeFragment currentHome = getCurrentHomeFragment();

        if (currentHome != null) {
            currentHome.updateSunscreenStatus(event);
        }

        showSunscreenNotification(event);
    }

    public boolean isSunscreenTimerRunning() {
        return sunscreenTimerRunning;
    }

    public int getRemainingSunscreenSeconds() {
        if (!sunscreenTimerRunning) {
            return 0;
        }

        long remainingMillis =
                sunscreenEndTimeMillis - System.currentTimeMillis();

        if (remainingMillis <= 0L) {
            return 0;
        }

        return (int) Math.ceil(remainingMillis / 1000.0);
    }

    public void refreshSunscreenTimerDisplay() {
        if (!sunscreenTimerRunning) {
            return;
        }

        if (getRemainingSunscreenSeconds() <= 0) {
            finishSunscreenTimer();
        } else {
            updateSunscreenTimerDisplay();
        }
    }

    // ---------------------------------------------------------
    // HOME FRAGMENT
    // ---------------------------------------------------------

    private HomeFragment getCurrentHomeFragment() {
        Fragment current =
                getSupportFragmentManager().findFragmentById(
                        R.id.fragmentContainer
                );

        if (current instanceof HomeFragment) {
            homeFragment = (HomeFragment) current;
            return homeFragment;
        }

        return null;
    }

    // ---------------------------------------------------------
    // BOTTOM NAVIGATION
    // ---------------------------------------------------------

    private void initializeNavigation() {
        navHome = findViewById(R.id.navHome);
        navAnalytics = findViewById(R.id.navAnalytics);
        navReports = findViewById(R.id.navReports);
        navSaferTimes = findViewById(R.id.navSaferTimes);
        navSettings = findViewById(R.id.navSettings);

        navHome.setOnClickListener(v -> showFragment(0));
        navAnalytics.setOnClickListener(v -> showFragment(1));
        navReports.setOnClickListener(v -> showFragment(2));
        navSaferTimes.setOnClickListener(v -> showFragment(3));
        navSettings.setOnClickListener(v -> showFragment(4));

        updateNavigationAppearance();

        Button testEmergencyButton = findViewById(R.id.btnTestEmergency);

        if (testEmergencyButton != null) {
            testEmergencyButton.setOnClickListener(v -> {
                Log.d(TAG, "TEST EMERGENCY REQUESTED.");

                if (!deviceConnected) {
                    Toast.makeText(
                            this,
                            "Connect your SunSense device before testing the emergency system.",
                            Toast.LENGTH_LONG
                    ).show();
                    return;
                }

                if (emergencyPromptShowing) {
                    Toast.makeText(
                            this,
                            "An emergency prompt is already active.",
                            Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                sendDeviceCommand("TEST_EMERGENCY");
            });
        }
    }

    private void showFragment(int position) {
        Fragment fragment;

        switch (position) {
            case 1:
                fragment = new AnalyticsFragment();
                break;
            case 2:
                fragment = new ReportsFragment();
                break;
            case 3:
                fragment = new SaferTimesFragment();
                break;
            case 4:
                fragment = new SettingsFragment();
                break;
            default:
                if (homeFragment == null) {
                    homeFragment = new HomeFragment();
                }
                fragment = homeFragment;
                position = 0;
                break;
        }

        selectedNavigation = position;

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit();

        getSupportFragmentManager().executePendingTransactions();

        updateNavigationAppearance();

        if (position == 0) {
            HomeFragment currentHome = getCurrentHomeFragment();

            if (currentHome != null) {
                if (latestSensorData != null) {
                    currentHome.updateSensorData(latestSensorData);
                    currentHome.updateDailyHighs(highestUV, highestHeat);
                }

                if (latestSunscreenEvent != null) {
                    currentHome.updateSunscreenStatus(latestSunscreenEvent);
                }

                refreshSunscreenTimerDisplay();

                currentHome.updateConnectionStatus(
                        deviceConnected ? "Connected" : "Offline",
                        deviceConnected
                                ? "ESP32-C3 connected • Receiving live data"
                                : "Connect your device to begin monitoring.",
                        deviceConnected
                );
            }
        }
    }

    private void updateNavigationAppearance() {
        if (navHome == null) {
            return;
        }

        View[] navigationItems = {
                navHome,
                navAnalytics,
                navReports,
                navSaferTimes,
                navSettings
        };

        for (int i = 0; i < navigationItems.length; i++) {
            View item = navigationItems[i];

            if (item == null) {
                continue;
            }

            boolean selected = i == selectedNavigation;
            item.setSelected(selected);

            if (item instanceof android.view.ViewGroup) {
                android.view.ViewGroup group =
                        (android.view.ViewGroup) item;

                for (int j = 0; j < group.getChildCount(); j++) {
                    View child = group.getChildAt(j);

                    if (child instanceof TextView) {
                        ((TextView) child).setTextColor(
                                selected ? 0xFFB7A0FF : 0xFF85858E
                        );
                    }
                }
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("selected_navigation", selectedNavigation);
        super.onSaveInstanceState(outState);
    }

    // ---------------------------------------------------------
    // BLUETOOTH PERMISSIONS
    // ---------------------------------------------------------

    public void checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
            });
        } else {
            permissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION
            });
        }
    }

    // ---------------------------------------------------------
    // BLUETOOTH SCANNING
    // ---------------------------------------------------------

    private void startScanning() {
        updateConnectionStatus(
                "Scanning",
                "Searching for ESP32-C3...",
                false
        );

        HomeFragment currentHome = getCurrentHomeFragment();

        if (currentHome != null) {
            currentHome.resetSensorDisplay();
        }

        bluetoothScanner.startScan(new SunSenseBluetooth.ScanListener() {
            @Override
            public void onDeviceFound(BluetoothDevice device) {
                runOnUiThread(() -> {
                    updateConnectionStatus(
                            "Device found",
                            "SunSense device found!",
                            false
                    );
                    connectToDevice(device);
                });
            }

            @Override
            public void onScanFinished() {
                runOnUiThread(() -> {
                    if (!deviceConnected) {
                        updateConnectionStatus(
                                "Device not found",
                                "No SunSense device detected.",
                                false
                        );
                    }
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() ->
                        updateConnectionStatus(
                                "Bluetooth error",
                                message,
                                false
                        )
                );
            }
        });
    }

    // ---------------------------------------------------------
    // BLUETOOTH CONNECTION
    // ---------------------------------------------------------

    private void connectToDevice(BluetoothDevice device) {
        updateConnectionStatus(
                "Connecting",
                "Connecting to SunSense...",
                false
        );

        bluetoothConnection.connect(
                device,
                new SunSenseConnection.ConnectionListener() {
                    @Override
                    public void onConnected() {
                        runOnUiThread(() -> {
                            deviceConnected = true;
                            flushPendingSunscreenReminderState();

                            updateConnectionStatus(
                                    "Connected",
                                    "ESP32-C3 connected • Receiving live data",
                                    true
                            );

                            Log.d(TAG, "SunSense BLE connection established.");

                            // Automatically synchronize ESP32 time after BLE connection.
                            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                                if (deviceConnected) {
                                    long unixTimestampSeconds =
                                            System.currentTimeMillis() / 1000L;

                                    sendDeviceCommand("TIME=" + unixTimestampSeconds);

                                    Log.d(
                                            TAG,
                                            "TIME SYNC COMMAND SENT: " + unixTimestampSeconds
                                    );
                                }
                            }, 1000L);
                        });
                    }

                    @Override
                    public void onDisconnected() {
                        runOnUiThread(() -> {
                            deviceConnected = false;

                            updateConnectionStatus(
                                    "Offline",
                                    "Device disconnected",
                                    false
                            );

                            HomeFragment currentHome =
                                    getCurrentHomeFragment();

                            if (currentHome != null) {
                                currentHome.resetSensorDisplay();
                            }
                        });
                    }

                    @Override
                    public void onDataReceived(String data) {
                        runOnUiThread(() -> displaySensorData(data));
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            deviceConnected = false;

                            updateConnectionStatus(
                                    "Connection error",
                                    message,
                                    false
                            );

                            Log.e(TAG, "BLE error: " + message);
                        });
                    }
                }
        );
    }

    // ---------------------------------------------------------
    // LIVE SENSOR DATA AND BLE EVENTS
    // ---------------------------------------------------------

    private void displaySensorData(String data) {
        try {
            JSONObject json = new JSONObject(data);
            String type = json.optString("type", "");

            if (!"LIVE".equals(type)) {
                handleEmergencyEvent(json, type);
                return;
            }

            deviceConnected = true;

            JSONObject liveData = new JSONObject();

            liveData.put("type", "LIVE");
            liveData.put("temperature", json.optDouble("t", 0));
            liveData.put("humidity", json.optDouble("h", 0));
            liveData.put("heat_index", json.optDouble("hi", 0));
            liveData.put("uv_index", json.optDouble("uv", 0));
            liveData.put("uv_dose", json.optDouble("ud", 0));
            liveData.put("heart_rate", json.optDouble("hr", 0));

            String mode = json.optString("mode", "unknown")
                    .trim()
                    .toLowerCase(Locale.ROOT);

            liveData.put("mode", mode);
            liveData.put("activity_type", json.optString("act", "UNKNOWN"));
            liveData.put("in_shade", json.optBoolean("sh", false));
            liveData.put("sensor_covered", json.optBoolean("cov", false));
            liveData.put("heat_level", json.optInt("hl", 0));
            liveData.put("uv_level", json.optInt("ul", 0));
            liveData.put("strain_score", json.optInt("ss", 0));

            double uvIndex = liveData.optDouble("uv_index");
            double heatIndex = liveData.optDouble("heat_index");

            highestUV = Math.max(highestUV, uvIndex);
            highestHeat = Math.max(highestHeat, heatIndex);

            latestSensorData = new JSONObject(liveData.toString());

            HomeFragment currentHome = getCurrentHomeFragment();

            if (currentHome != null) {
                currentHome.updateSensorData(liveData);
                currentHome.updateDailyHighs(highestUV, highestHeat);

                currentHome.updateConnectionStatus(
                        "Connected",
                        "ESP32-C3 connected • Live readings updating",
                        true
                );
            }

            Log.d(TAG, "LIVE DATA RECEIVED: " + liveData);
            uploadSensorData(liveData);

        } catch (Exception e) {
            Log.e(TAG, "Invalid BLE JSON: " + e.getMessage(), e);
        }
    }

    private void updateConnectionStatus(
            String status,
            String details,
            boolean connected
    ) {
        HomeFragment currentHome = getCurrentHomeFragment();

        if (currentHome != null) {
            currentHome.updateConnectionStatus(
                    status,
                    details,
                    connected
            );
        }
    }

    public JSONObject getLatestSensorData() {
        return latestSensorData;
    }

    public boolean isDeviceConnected() {
        return deviceConnected;
    }

    // ---------------------------------------------------------
    // SEND COMMANDS TO ESP32
    // ---------------------------------------------------------

    public void sendDeviceCommand(String command) {
        if (!deviceConnected || bluetoothConnection == null) {
            Log.w(TAG, "Cannot send command. SunSense device is disconnected.");

            Toast.makeText(
                    this,
                    "SunSense device is not connected.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        try {
            bluetoothConnection.sendCommand(command);
            Log.d(TAG, "DEVICE COMMAND SENT: " + command);
        } catch (Exception e) {
            Log.e(TAG, "Unable to send device command: " + command, e);

            Toast.makeText(
                    this,
                    "Unable to send command to SunSense.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    // ---------------------------------------------------------
    // SUNSCREEN REMINDER LED SYNCHRONIZATION
    // ---------------------------------------------------------

    private void setSunscreenReminderLed(boolean active) {
        pendingSunscreenReminderState = active;
        flushPendingSunscreenReminderState();
    }

    private void flushPendingSunscreenReminderState() {
        if (!deviceConnected ||
                bluetoothConnection == null ||
                pendingSunscreenReminderState == null) {
            return;
        }

        String command = pendingSunscreenReminderState
                ? "SUNSCREEN_REMINDER=ON"
                : "SUNSCREEN_REMINDER=OFF";

        try {
            bluetoothConnection.sendCommand(command);

            Log.d(TAG, "SUNSCREEN LED COMMAND SENT: " + command);

            pendingSunscreenReminderState = null;

        } catch (Exception e) {
            Log.e(TAG, "Unable to synchronize sunscreen LED state.", e);
        }
    }

    // ---------------------------------------------------------
    // BLE EVENT HANDLING
    // ---------------------------------------------------------

    private void handleEmergencyEvent(JSONObject event, String type) {
        switch (type) {
            case "EMERGENCY_PROMPT":
                uploadEmergencyEvent(event, type);
                showEmergencyPrompt(event);

                Log.d(
                        TAG,
                        event.optBoolean("is_test", false)
                                ? "TEST EMERGENCY PROMPT RECEIVED."
                                : "REAL EMERGENCY PROMPT RECEIVED."
                );
                break;

            case "EMERGENCY":
                uploadEmergencyEvent(event, type);

                String status = event.optString(
                        "status",
                        ""
                ).trim().toUpperCase(Locale.ROOT);

                if ("NO_RESPONSE".equals(status)) {
                    showEmergencyConfirmed(event);
                    requestEmergencySms(event);

                    Log.d(
                            TAG,
                            event.optBoolean("is_test", false)
                                    ? "TEST EMERGENCY: NO RESPONSE."
                                    : "REAL EMERGENCY: NO RESPONSE."
                    );
                }
                break;

            case "EMERGENCY_ACK":
                uploadEmergencyEvent(event, type);
                dismissEmergencyPrompt();

                Log.d(
                        TAG,
                        event.optBoolean("is_test", false)
                                ? "TEST EMERGENCY ACKNOWLEDGED."
                                : "REAL EMERGENCY ACKNOWLEDGED."
                );
                break;

            case "EMERGENCY_CANCELLED":
                uploadEmergencyEvent(event, type);
                dismissEmergencyPrompt();
                Log.d(TAG, "EMERGENCY CANCELLED.");
                break;

            case "SUNSCREEN_STATUS":
                latestSunscreenEvent = event;

                HomeFragment currentHome = getCurrentHomeFragment();

                if (currentHome != null) {
                    currentHome.updateSunscreenStatus(event);
                }
                break;

            case "SUNSCREEN_REMINDER":
                latestSunscreenEvent = event;

                HomeFragment reminderHome = getCurrentHomeFragment();

                if (reminderHome != null) {
                    reminderHome.updateSunscreenStatus(event);
                }

                showSunscreenNotification(event);
                break;

            case "SUNSCREEN_ACK":
                latestSunscreenEvent = event;
                setSunscreenReminderLed(false);
                dismissSunscreenNotification();

                HomeFragment acknowledgedHome =
                        getCurrentHomeFragment();

                if (acknowledgedHome != null) {
                    acknowledgedHome.updateSunscreenStatus(event);
                }
                break;

            default:
                Log.d(TAG, "Ignoring non-LIVE message: " + type);
                break;
        }
    }

    // ---------------------------------------------------------
    // PRIMARY EMERGENCY PROMPT
    // ---------------------------------------------------------

    private void showEmergencyPrompt(JSONObject event) {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        if (emergencyPromptShowing) {
            return;
        }

        emergencyDialogIsTest =
                event != null && event.optBoolean("is_test", false);

        emergencyPromptShowing = true;
        emergencyCountdownFinished = false;

        emergencyPromptEndTime =
                SystemClock.elapsedRealtime() + EMERGENCY_RESPONSE_DURATION;

        createEmergencyPromptDialog();
        startEmergencyCountdown();
    }

    private void createEmergencyPromptDialog() {
        emergencyDialog = new Dialog(this);
        emergencyDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(25), dp(24), dp(22));
        root.setBackground(roundedBackground(COLOR_BACKGROUND, 28));

        TextView icon = new TextView(this);
        icon.setText("!");
        icon.setTextColor(emergencyDialogIsTest ? COLOR_PURPLE : COLOR_RED);
        icon.setTextSize(30);
        icon.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(roundedBackground(
                emergencyDialogIsTest ? 0xFF39324F : COLOR_SOFT_RED,
                100
        ));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(64), dp(64));
        iconParams.gravity = Gravity.CENTER;
        iconParams.bottomMargin = dp(16);
        root.addView(icon, iconParams);

        TextView category = new TextView(this);
        category.setText(
                emergencyDialogIsTest
                        ? "TEST EMERGENCY"
                        : "EMERGENCY ALERT"
        );
        category.setTextColor(
                emergencyDialogIsTest ? COLOR_PURPLE : COLOR_RED
        );
        category.setTextSize(12);
        category.setLetterSpacing(0.12f);
        category.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        category.setGravity(Gravity.CENTER);
        root.addView(category);

        emergencyDialogTitle = new TextView(this);
        emergencyDialogTitle.setText(
                emergencyDialogIsTest
                        ? "Emergency system test"
                        : "Are you okay?"
        );
        emergencyDialogTitle.setTextColor(Color.WHITE);
        emergencyDialogTitle.setTextSize(23);
        emergencyDialogTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        emergencyDialogTitle.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams titleParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        titleParams.topMargin = dp(8);
        root.addView(emergencyDialogTitle, titleParams);

        TextView description = new TextView(this);
        description.setText(
                emergencyDialogIsTest
                        ? "This is a test of your SunSense emergency response system. Acknowledge the alert to stop the test."
                        : "SunSense has detected a possible emergency. Please confirm that you are safe."
        );
        description.setTextColor(COLOR_MUTED);
        description.setTextSize(14);
        description.setGravity(Gravity.CENTER);
        description.setLineSpacing(dp(4), 1f);

        LinearLayout.LayoutParams descriptionParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        descriptionParams.topMargin = dp(10);
        descriptionParams.bottomMargin = dp(20);
        root.addView(description, descriptionParams);

        emergencyCountdownView = new EmergencyCountdownView(this);

        emergencyCountdownText = new TextView(this);
        emergencyCountdownText.setText("00:45");
        emergencyCountdownText.setTextColor(Color.WHITE);
        emergencyCountdownText.setTextSize(31);
        emergencyCountdownText.setTypeface(
                Typeface.create("sans-serif", Typeface.BOLD)
        );
        emergencyCountdownText.setGravity(Gravity.CENTER);

        FrameLayout timerFrame = new FrameLayout(this);

        timerFrame.addView(
                emergencyCountdownView,
                new FrameLayout.LayoutParams(
                        dp(150),
                        dp(150),
                        Gravity.CENTER
                )
        );

        LinearLayout timerTextContainer = new LinearLayout(this);
        timerTextContainer.setOrientation(LinearLayout.VERTICAL);
        timerTextContainer.setGravity(Gravity.CENTER);

        timerTextContainer.addView(emergencyCountdownText);

        TextView secondsLabel = new TextView(this);
        secondsLabel.setText("SECONDS LEFT");
        secondsLabel.setTextColor(COLOR_MUTED);
        secondsLabel.setTextSize(9);
        secondsLabel.setLetterSpacing(0.12f);
        secondsLabel.setGravity(Gravity.CENTER);

        timerTextContainer.addView(secondsLabel);

        timerFrame.addView(
                timerTextContainer,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                )
        );

        LinearLayout.LayoutParams timerFrameParams =
                new LinearLayout.LayoutParams(dp(150), dp(150));
        timerFrameParams.gravity = Gravity.CENTER;
        timerFrameParams.bottomMargin = dp(14);
        root.addView(timerFrame, timerFrameParams);

        emergencyCountdownStatus = new TextView(this);
        emergencyCountdownStatus.setText("Tap below if you are safe");
        emergencyCountdownStatus.setTextColor(COLOR_MUTED);
        emergencyCountdownStatus.setTextSize(12);
        emergencyCountdownStatus.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams statusParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        statusParams.bottomMargin = dp(20);
        root.addView(emergencyCountdownStatus, statusParams);

        emergencyAcknowledgeButton = new Button(this);
        emergencyAcknowledgeButton.setText("I'M OK");
        emergencyAcknowledgeButton.setTextColor(Color.WHITE);
        emergencyAcknowledgeButton.setTextSize(14);
        emergencyAcknowledgeButton.setTypeface(
                Typeface.DEFAULT,
                Typeface.BOLD
        );
        emergencyAcknowledgeButton.setAllCaps(false);
        emergencyAcknowledgeButton.setBackground(
                roundedBackground(COLOR_PURPLE, 16)
        );

        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(52)
                );
        root.addView(emergencyAcknowledgeButton, buttonParams);

        TextView physicalButtonHint = new TextView(this);
        physicalButtonHint.setText(
                "You can also acknowledge using your SunSense device button."
        );
        physicalButtonHint.setTextColor(COLOR_MUTED);
        physicalButtonHint.setTextSize(11);
        physicalButtonHint.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams hintParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        hintParams.topMargin = dp(14);
        root.addView(physicalButtonHint, hintParams);

        emergencyAcknowledgeButton.setOnClickListener(v -> {
            if (!deviceConnected) {
                Toast.makeText(
                        MainActivity.this,
                        "Your SunSense device is disconnected. Reconnect before acknowledging.",
                        Toast.LENGTH_LONG
                ).show();
                return;
            }

            sendDeviceCommand("ACK");
            dismissEmergencyPrompt();

            Toast.makeText(
                    MainActivity.this,
                    "Emergency acknowledgment sent.",
                    Toast.LENGTH_SHORT
            ).show();
        });

        emergencyDialog.setContentView(root);
        emergencyDialog.setCancelable(false);
        emergencyDialog.setCanceledOnTouchOutside(false);

        emergencyDialog.show();

        Window window = emergencyDialog.getWindow();

        if (window != null) {
            window.setBackgroundDrawableResource(
                    android.R.color.transparent
            );

            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (
                    getResources().getDisplayMetrics().widthPixels * 0.90f
            );
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
        }
    }

    // ---------------------------------------------------------
    // EMERGENCY COUNTDOWN
    // ---------------------------------------------------------

    private void startEmergencyCountdown() {
        stopEmergencyCountdown();

        emergencyCountdownRunnable = new Runnable() {
            @Override
            public void run() {
                if (!emergencyPromptShowing ||
                        emergencyDialog == null ||
                        !emergencyDialog.isShowing()) {
                    return;
                }

                long remaining =
                        emergencyPromptEndTime -
                                SystemClock.elapsedRealtime();

                if (remaining <= 0L) {
                    emergencyCountdownFinished = true;

                    if (emergencyCountdownText != null) {
                        emergencyCountdownText.setText("00:00");
                    }

                    if (emergencyCountdownView != null) {
                        emergencyCountdownView.setProgress(0);
                    }

                    if (emergencyCountdownStatus != null) {
                        emergencyCountdownStatus.setText(
                                "Waiting for device confirmation..."
                        );
                    }

                    if (emergencyDialogTitle != null) {
                        emergencyDialogTitle.setText(
                                "Response time ended"
                        );
                    }

                    emergencyCountdownRunnable = null;
                    return;
                }

                int secondsRemaining =
                        (int) Math.ceil(remaining / 1000.0);

                if (emergencyCountdownText != null) {
                    emergencyCountdownText.setText(
                            String.format(
                                    Locale.US,
                                    "00:%02d",
                                    secondsRemaining
                            )
                    );
                }

                if (emergencyCountdownView != null) {
                    int progress = (int) (
                            remaining * 100.0 /
                                    EMERGENCY_RESPONSE_DURATION
                    );

                    emergencyCountdownView.setProgress(progress);
                }

                emergencyHandler.postDelayed(this, 1000L);
            }
        };

        emergencyHandler.post(emergencyCountdownRunnable);
    }

    // ---------------------------------------------------------
    // DISMISS EMERGENCY PROMPTS
    // ---------------------------------------------------------

    private void dismissEmergencyPrompt() {
        stopEmergencyCountdown();

        emergencyPromptShowing = false;
        emergencyDialogIsTest = false;
        emergencyCountdownFinished = false;
        emergencyPromptEndTime = 0L;

        if (emergencyDialog != null) {
            if (emergencyDialog.isShowing()) {
                emergencyDialog.dismiss();
            }

            emergencyDialog = null;
        }

        emergencyCountdownView = null;
        emergencyCountdownText = null;
        emergencyCountdownStatus = null;
        emergencyDialogTitle = null;
        emergencyAcknowledgeButton = null;
    }

    private void dismissConfirmedEmergencyDialog() {
        if (confirmedEmergencyDialog != null) {
            if (confirmedEmergencyDialog.isShowing()) {
                confirmedEmergencyDialog.dismiss();
            }

            confirmedEmergencyDialog = null;
        }
    }

    // ---------------------------------------------------------
    // SECONDARY EMERGENCY DIALOG
    // ---------------------------------------------------------

    private void showEmergencyConfirmed(JSONObject event) {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        boolean isTest =
                event != null && event.optBoolean("is_test", false);

        dismissEmergencyPrompt();
        dismissConfirmedEmergencyDialog();

        confirmedEmergencyDialog = new Dialog(this);
        confirmedEmergencyDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(25), dp(24), dp(22));
        root.setBackground(roundedBackground(COLOR_BACKGROUND, 26));

        TextView icon = new TextView(this);
        icon.setText("!");
        icon.setTextColor(isTest ? COLOR_PURPLE : COLOR_RED);
        icon.setTextSize(30);
        icon.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(roundedBackground(
                isTest ? 0xFF39324F : COLOR_SOFT_RED,
                100
        ));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(64), dp(64));
        iconParams.gravity = Gravity.CENTER;
        iconParams.bottomMargin = dp(16);
        root.addView(icon, iconParams);

        TextView category = new TextView(this);
        category.setText(
                isTest ? "TEST RESULT" : "EMERGENCY STATUS"
        );
        category.setTextColor(isTest ? COLOR_PURPLE : COLOR_RED);
        category.setTextSize(12);
        category.setLetterSpacing(0.12f);
        category.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        category.setGravity(Gravity.CENTER);
        root.addView(category);

        TextView title = new TextView(this);
        title.setText(
                isTest
                        ? "Test emergency confirmed"
                        : "No response received"
        );
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams titleParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        titleParams.topMargin = dp(8);
        root.addView(title, titleParams);

        TextView message = new TextView(this);
        message.setText(
                isTest
                        ? "The test emergency was not acknowledged within 45 seconds. SunSense has triggered the test notification flow."
                        : "The user did not acknowledge the SunSense emergency prompt within 45 seconds. The emergency notification flow has been triggered."
        );
        message.setTextColor(COLOR_MUTED);
        message.setTextSize(14);
        message.setGravity(Gravity.CENTER);
        message.setLineSpacing(dp(4), 1f);

        LinearLayout.LayoutParams messageParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        messageParams.topMargin = dp(12);
        messageParams.bottomMargin = dp(18);
        root.addView(message, messageParams);

        TextView smsNote = new TextView(this);
        smsNote.setText(
                "SunSense will attempt to send an SMS with the phone's location to the saved emergency contact(s)."
        );
        smsNote.setTextColor(Color.WHITE);
        smsNote.setTextSize(12);
        smsNote.setGravity(Gravity.CENTER);
        smsNote.setPadding(dp(12), dp(12), dp(12), dp(12));
        smsNote.setBackground(roundedBackground(COLOR_PANEL, 14));
        root.addView(smsNote);

        Button okButton = new Button(this);
        okButton.setText("OK");
        okButton.setTextColor(Color.WHITE);
        okButton.setTextSize(14);
        okButton.setAllCaps(false);
        okButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        okButton.setBackground(roundedBackground(
                isTest ? COLOR_PURPLE : COLOR_RED,
                16
        ));

        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(50)
                );
        buttonParams.topMargin = dp(20);
        root.addView(okButton, buttonParams);

        okButton.setOnClickListener(
                v -> dismissConfirmedEmergencyDialog()
        );

        confirmedEmergencyDialog.setContentView(root);
        confirmedEmergencyDialog.setCancelable(false);
        confirmedEmergencyDialog.setCanceledOnTouchOutside(false);

        confirmedEmergencyDialog.show();

        Window window = confirmedEmergencyDialog.getWindow();

        if (window != null) {
            window.setBackgroundDrawableResource(
                    android.R.color.transparent
            );

            WindowManager.LayoutParams params = new WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = (int) (
                    getResources().getDisplayMetrics().widthPixels * 0.90f
            );
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
        }
    }

    // ---------------------------------------------------------
    // DIALOG DESIGN HELPERS
    // ---------------------------------------------------------

    private int dp(float value) {
        return (int) (
                value * getResources().getDisplayMetrics().density + 0.5f
        );
    }

    private GradientDrawable roundedBackground(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    // ---------------------------------------------------------
    // EMERGENCY COUNTDOWN RING
    // ---------------------------------------------------------

    private class EmergencyCountdownView extends View {

        private final Paint backgroundPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Paint progressPaint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RectF arcBounds = new RectF();

        private int progress = 100;

        EmergencyCountdownView(MainActivity context) {
            super(context);

            backgroundPaint.setStyle(Paint.Style.STROKE);
            backgroundPaint.setStrokeWidth(dp(9));
            backgroundPaint.setColor(0xFF414154);
            backgroundPaint.setStrokeCap(Paint.Cap.ROUND);

            progressPaint.setStyle(Paint.Style.STROKE);
            progressPaint.setStrokeWidth(dp(9));
            progressPaint.setStrokeCap(Paint.Cap.ROUND);
            progressPaint.setColor(COLOR_PURPLE);
        }

        void setProgress(int value) {
            progress = Math.max(0, Math.min(100, value));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            float stroke = dp(9);
            float inset = stroke / 2f + dp(3);

            arcBounds.set(
                    inset,
                    inset,
                    getWidth() - inset,
                    getHeight() - inset
            );

            canvas.drawArc(
                    arcBounds,
                    0,
                    360,
                    false,
                    backgroundPaint
            );

            progressPaint.setColor(
                    progress <= 20 ? COLOR_RED : COLOR_PURPLE
            );

            canvas.drawArc(
                    arcBounds,
                    -90,
                    360f * progress / 100f,
                    false,
                    progressPaint
            );
        }
    }

    // ---------------------------------------------------------
    // EMERGENCY SMS PERMISSION AND LOCATION PERMISSION
    // ---------------------------------------------------------

    private void requestEmergencySms(JSONObject event) {
        if (event == null) {
            return;
        }

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.SEND_SMS
        ) != PackageManager.PERMISSION_GRANTED) {

            pendingEmergencySmsEvent = event;

            smsPermissionLauncher.launch(
                    Manifest.permission.SEND_SMS
            );

            return;
        }

        requestEmergencyLocation(event);
    }

    private void requestEmergencyLocation(JSONObject event) {
        if (event == null) {
            return;
        }

        boolean fineGranted =
                ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        boolean coarseGranted =
                ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        if (!fineGranted && !coarseGranted) {
            pendingLocationEmergencyEvent = event;

            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });

            return;
        }

        obtainEmergencyLocation(event);
    }

    // ---------------------------------------------------------
    // GET THE PHONE'S CURRENT LOCATION
    // ---------------------------------------------------------

    private void obtainEmergencyLocation(JSONObject event) {
        if (event == null) {
            return;
        }

        pendingLocationEmergencyEvent = event;
        bestEmergencyLocation = null;
        locationLookupFinished = false;

        locationManager = (LocationManager)
                getSystemService(LOCATION_SERVICE);

        if (locationManager == null) {
            Log.e(TAG, "Location manager unavailable.");
            finishEmergencyLocationLookup(null);
            return;
        }

        boolean fineGranted =
                ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        boolean coarseGranted =
                ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        if (!fineGranted && !coarseGranted) {
            finishEmergencyLocationLookup(null);
            return;
        }

        boolean gpsEnabled = false;
        boolean networkEnabled = false;

        try {
            gpsEnabled = locationManager.isProviderEnabled(
                    LocationManager.GPS_PROVIDER
            );
        } catch (Exception e) {
            Log.w(TAG, "GPS provider unavailable.", e);
        }

        try {
            networkEnabled = locationManager.isProviderEnabled(
                    LocationManager.NETWORK_PROVIDER
            );
        } catch (Exception e) {
            Log.w(TAG, "Network provider unavailable.", e);
        }

        try {
            // Try a recent cached GPS location first.
            if (fineGranted && gpsEnabled) {
                Location cachedGps =
                        locationManager.getLastKnownLocation(
                                LocationManager.GPS_PROVIDER
                        );

                considerEmergencyLocation(cachedGps);
            }

            // Also check the network-based cached location.
            if ((fineGranted || coarseGranted) && networkEnabled) {
                Location cachedNetwork =
                        locationManager.getLastKnownLocation(
                                LocationManager.NETWORK_PROVIDER
                        );

                considerEmergencyLocation(cachedNetwork);
            }

            if (!gpsEnabled && !networkEnabled) {
                Log.w(TAG, "No location provider is enabled.");
                finishEmergencyLocationLookup(bestEmergencyLocation);
                return;
            }

            emergencyLocationListener = new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    if (location == null || locationLookupFinished) {
                        return;
                    }

                    Log.d(
                            TAG,
                            "Location received: "
                                    + location.getLatitude()
                                    + ", "
                                    + location.getLongitude()
                    );

                    considerEmergencyLocation(location);

                    // A reasonably accurate fix can be used immediately.
                    if (bestEmergencyLocation != null &&
                            bestEmergencyLocation.hasAccuracy() &&
                            bestEmergencyLocation.getAccuracy() <= 30f) {
                        finishEmergencyLocationLookup(bestEmergencyLocation);
                    }
                }

                @Override
                public void onProviderEnabled(String provider) {
                    Log.d(TAG, "Location provider enabled: " + provider);
                }

                @Override
                public void onProviderDisabled(String provider) {
                    Log.w(TAG, "Location provider disabled: " + provider);
                }

                @Override
                public void onStatusChanged(
                        String provider,
                        int status,
                        android.os.Bundle extras
                ) {
                    // No additional action required.
                }
            };

            // Request one update from GPS when precise permission is granted.
            if (fineGranted && gpsEnabled) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        0L,
                        0f,
                        emergencyLocationListener,
                        Looper.getMainLooper()
                );
            }

            // Network location can provide a faster approximate fix.
            if ((fineGranted || coarseGranted) && networkEnabled) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        0L,
                        0f,
                        emergencyLocationListener,
                        Looper.getMainLooper()
                );
            }

            // Do not wait indefinitely for a GPS fix.
            locationTimeoutRunnable = () -> {
                Log.w(TAG, "Emergency location lookup timed out.");
                finishEmergencyLocationLookup(bestEmergencyLocation);
            };

            locationHandler.postDelayed(
                    locationTimeoutRunnable,
                    LOCATION_TIMEOUT
            );

            // If a recent cached location already exists, allow a short
            // opportunity for a more accurate location before finishing.
            if (bestEmergencyLocation != null) {
                locationHandler.postDelayed(() -> {
                    if (!locationLookupFinished) {
                        finishEmergencyLocationLookup(bestEmergencyLocation);
                    }
                }, 3000L);
            }

        } catch (SecurityException e) {
            Log.e(TAG, "Location permission error.", e);
            finishEmergencyLocationLookup(bestEmergencyLocation);

        } catch (Exception e) {
            Log.e(TAG, "Unable to retrieve emergency location.", e);
            finishEmergencyLocationLookup(bestEmergencyLocation);
        }
    }

    private void considerEmergencyLocation(Location location) {
        if (location == null) {
            return;
        }

        // Ignore cached locations older than five minutes.
        long locationAge =
                System.currentTimeMillis() - location.getTime();

        if (locationAge > MAX_CACHED_LOCATION_AGE) {
            Log.d(TAG, "Ignoring outdated cached location.");
            return;
        }

        if (bestEmergencyLocation == null) {
            bestEmergencyLocation = new Location(location);
            return;
        }

        boolean newIsMoreAccurate =
                location.hasAccuracy() &&
                        (!bestEmergencyLocation.hasAccuracy() ||
                                location.getAccuracy() <
                                        bestEmergencyLocation.getAccuracy());

        boolean newIsNewer =
                location.getTime() > bestEmergencyLocation.getTime();

        if (newIsMoreAccurate || newIsNewer) {
            bestEmergencyLocation = new Location(location);
        }
    }

    // ---------------------------------------------------------
    // FINISH LOCATION LOOKUP AND PREPARE SMS LOCATION TEXT
    // ---------------------------------------------------------

    private void finishEmergencyLocationLookup(Location location) {
        if (locationLookupFinished) {
            return;
        }

        locationLookupFinished = true;

        if (locationTimeoutRunnable != null) {
            locationHandler.removeCallbacks(locationTimeoutRunnable);
            locationTimeoutRunnable = null;
        }

        if (locationManager != null &&
                emergencyLocationListener != null) {
            try {
                locationManager.removeUpdates(emergencyLocationListener);
            } catch (SecurityException e) {
                Log.w(TAG, "Could not remove location updates.", e);
            } catch (Exception e) {
                Log.w(TAG, "Location listener cleanup failed.", e);
            }
        }

        emergencyLocationListener = null;

        JSONObject event = pendingLocationEmergencyEvent;
        pendingLocationEmergencyEvent = null;

        if (event == null) {
            return;
        }

        if (location == null) {
            Log.w(TAG, "No emergency location available.");
            sendEmergencySms(event, null);
            return;
        }

        final Location finalLocation = new Location(location);

        Log.d(
                TAG,
                "Using emergency location: "
                        + finalLocation.getLatitude()
                        + ", "
                        + finalLocation.getLongitude()
        );

        // Reverse geocoding can take time, so do it off the main thread.
        new Thread(() -> {
            String locationDetails =
                    createEmergencyLocationText(finalLocation);

            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    sendEmergencySms(event, locationDetails);
                }
            });
        }).start();
    }
    private String createEmergencyLocationText(Location location) {
        double latitude = location.getLatitude();
        double longitude = location.getLongitude();

        String placeName = "Address unavailable";

        try {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());

            if (Geocoder.isPresent()) {
                List<Address> addresses =
                        geocoder.getFromLocation(latitude, longitude, 1);

                if (addresses != null && !addresses.isEmpty()) {
                    Address address = addresses.get(0);

                    String addressLine = address.getAddressLine(0);

                    if (addressLine != null && !addressLine.trim().isEmpty()) {
                        placeName = addressLine;
                    } else {
                        String locality = address.getLocality();
                        String adminArea = address.getAdminArea();

                        if (locality != null && !locality.isEmpty()) {
                            placeName = locality;

                            if (adminArea != null && !adminArea.isEmpty()) {
                                placeName += ", " + adminArea;
                            }
                        }
                    }
                }
            }

        } catch (IOException e) {
            Log.e(TAG, "Unable to get location address.", e);
        } catch (Exception e) {
            Log.e(TAG, "Location name lookup failed.", e);
        }

        return "Location: " + placeName
                + "\nLatitude: " + String.format(Locale.US, "%.6f", latitude)
                + "\nLongitude: " + String.format(Locale.US, "%.6f", longitude);
    }

    private void addAddressPart(
            ArrayList<String> parts,
            String value
    ) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }

        String cleaned = value.trim();

        for (String existing : parts) {
            if (existing.equalsIgnoreCase(cleaned)) {
                return;
            }
        }

        parts.add(cleaned);
    }

    // ---------------------------------------------------------
    // SEND EMERGENCY SMS
    // ---------------------------------------------------------

    private void sendEmergencySms(JSONObject event, String locationDetails) {
        if (event == null) {
            return;
        }

        String type = event.optString("type", "");
        String status = event.optString("status", "");

        if (!"EMERGENCY".equals(type) ||
                !"NO_RESPONSE".equalsIgnoreCase(status)) {
            Log.d(
                    TAG,
                    "SMS skipped: not a confirmed no-response emergency."
            );
            return;
        }

        SharedPreferences preferences =
                getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE);

        boolean isTest = event.optBoolean("is_test", false);

        String eventKey = event.optString("event_id", "");

        if (eventKey.isEmpty()) {
            eventKey = event.optString("timestamp", "");
        }

        if (eventKey.isEmpty()) {
            long currentBucket = System.currentTimeMillis() / 10_000L;

            eventKey = "NO_RESPONSE_"
                    + (isTest ? "TEST" : "REAL")
                    + "_"
                    + currentBucket;
        }

        String previousEventKey = preferences.getString(
                KEY_LAST_SMS_EVENT,
                ""
        );

        if (eventKey.equals(previousEventKey)) {
            Log.d(TAG, "Duplicate emergency SMS event ignored.");
            return;
        }

        long now = System.currentTimeMillis();

        String fingerprint = (isTest ? "TEST" : "REAL")
                + "_NO_RESPONSE";

        if (fingerprint.equals(lastEmergencySmsFingerprint) &&
                now - lastEmergencySmsFingerprintTime < 10_000L) {
            Log.d(TAG, "Repeated emergency event ignored.");
            return;
        }

        JSONArray contacts;

        try {
            contacts = new JSONArray(
                    preferences.getString(
                            KEY_EMERGENCY_CONTACTS,
                            "[]"
                    )
            );
        } catch (Exception e) {
            Log.e(TAG, "Unable to read emergency contacts.", e);
            return;
        }

        if (contacts.length() == 0) {
            Log.w(
                    TAG,
                    "Emergency SMS skipped: no emergency contacts saved."
            );

            Toast.makeText(
                    this,
                    "No emergency contacts have been added.",
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        String message;

        if (isTest) {
            message =
                    "SUNSENSE TEST EMERGENCY: This is a TEST alert. " +
                            "The user did not acknowledge the test emergency " +
                            "within 45 seconds. Please confirm that you received this test message.";
        } else {
            message =
                    "SUNSENSE EMERGENCY: The user did not respond to the device's " +
                            "emergency prompt. Please check on them immediately.";

            if (latestSensorData != null) {
                message += "\nHeat index: "
                        + latestSensorData.optDouble("heat_index", 0)
                        + " C";

                message += "\nHeart rate: "
                        + latestSensorData.optDouble("heart_rate", 0)
                        + " BPM";
            }
        }

        // Add the phone's location to both real and test SMS messages.
        if (locationDetails != null && !locationDetails.trim().isEmpty()) {
            message += "\n\n" + locationDetails;
        } else {
            message += "\n\nLOCATION INFORMATION:\n"
                    + "Current location is unavailable. "
                    + "Please contact the user directly.";
        }

        int sentCount = 0;

        try {
            SmsManager smsManager = SmsManager.getDefault();

            for (int i = 0; i < contacts.length(); i++) {
                JSONObject contact = contacts.optJSONObject(i);

                if (contact == null) {
                    continue;
                }

                String name = contact.optString(
                        "name",
                        "Emergency Contact"
                );

                String phone = normalizePhilippineNumber(
                        contact.optString("phone", "")
                );

                if (phone.isEmpty()) {
                    Log.w(
                            TAG,
                            "Skipping invalid emergency contact: " + name
                    );
                    continue;
                }

                ArrayList<String> parts =
                        smsManager.divideMessage(message);

                smsManager.sendMultipartTextMessage(
                        phone,
                        null,
                        parts,
                        null,
                        null
                );

                sentCount++;

                Log.d(TAG, "Emergency SMS submitted for: " + name);
            }

            if (sentCount > 0) {
                preferences.edit()
                        .putString(KEY_LAST_SMS_EVENT, eventKey)
                        .apply();

                lastEmergencySmsFingerprint = fingerprint;
                lastEmergencySmsFingerprintTime = now;

                Toast.makeText(
                        this,
                        "Emergency SMS submitted to "
                                + sentCount
                                + " contact(s).",
                        Toast.LENGTH_LONG
                ).show();

            } else {
                Log.w(
                        TAG,
                        "No valid emergency contact numbers were found."
                );

                Toast.makeText(
                        this,
                        "No valid emergency contact numbers were found.",
                        Toast.LENGTH_LONG
                ).show();
            }

        } catch (SecurityException e) {
            Log.e(TAG, "SMS permission error.", e);

            Toast.makeText(
                    this,
                    "SMS permission is required to contact emergency contacts.",
                    Toast.LENGTH_LONG
            ).show();

        } catch (Exception e) {
            Log.e(TAG, "Unable to send emergency SMS.", e);

            Toast.makeText(
                    this,
                    "Unable to submit emergency SMS messages.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private String normalizePhilippineNumber(String number) {
        if (number == null) {
            return "";
        }

        String cleaned = number.replaceAll("[\\s()\\-]", "");

        if (cleaned.startsWith("+63")) {
            return cleaned;
        }

        if (cleaned.startsWith("63")) {
            return "+" + cleaned;
        }

        if (cleaned.startsWith("09") && cleaned.length() == 11) {
            return "+63" + cleaned.substring(1);
        }

        if (cleaned.startsWith("9") && cleaned.length() == 10) {
            return "+63" + cleaned;
        }

        return "";
    }

    // ---------------------------------------------------------
    // EMERGENCY DATABASE UPLOAD
    // ---------------------------------------------------------

    private void uploadEmergencyEvent(JSONObject event, String type) {
        if (authToken == null || authToken.isEmpty()) {
            Log.e(
                    TAG,
                    "Emergency upload skipped: authentication token missing."
            );
            return;
        }

        try {
            JSONObject emergencyData = new JSONObject();

            emergencyData.put("event_type", type);
            emergencyData.put(
                    "is_test",
                    event.optBoolean("is_test", false) ? 1 : 0
            );

            String eventStatus = event.optString("status", "");

            if (eventStatus.isEmpty()) {
                eventStatus = event.optString("message", "");
            }

            if (eventStatus.isEmpty()) {
                eventStatus = event.optString("reason", "");
            }

            if (eventStatus.isEmpty()) {
                eventStatus = "UNKNOWN";
            }

            emergencyData.put("event_status", eventStatus);

            emergencyData.put(
                    "temperature",
                    getNullableNumber(latestSensorData, "temperature")
            );

            emergencyData.put(
                    "heat_index",
                    getNullableNumber(latestSensorData, "heat_index")
            );

            emergencyData.put(
                    "heart_rate",
                    getNullableNumber(latestSensorData, "heart_rate")
            );

            emergencyData.put(
                    "heat_level",
                    getNullableInteger(latestSensorData, "heat_level")
            );

            emergencyData.put(
                    "uv_level",
                    getNullableInteger(latestSensorData, "uv_level")
            );

            emergencyData.put(
                    "strain_score",
                    getNullableInteger(latestSensorData, "strain_score")
            );

            Log.d(TAG, "Uploading emergency event: " + emergencyData);

            apiClient.saveEmergency(
                    emergencyData,
                    authToken,
                    new ApiClient.ApiCallback() {
                        @Override
                        public void onSuccess(String response) {
                            try {
                                JSONObject result = new JSONObject(response);

                                if (result.optBoolean("success")) {
                                    Log.d(
                                            TAG,
                                            "EMERGENCY EVENT SAVED. Event ID: "
                                                    + result.optInt("event_id", -1)
                                    );
                                } else {
                                    Log.e(
                                            TAG,
                                            "EMERGENCY UPLOAD FAILED: "
                                                    + result.optString(
                                                    "message",
                                                    response
                                            )
                                    );
                                }
                            } catch (Exception e) {
                                Log.e(
                                        TAG,
                                        "Invalid emergency response: " + response,
                                        e
                                );
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "EMERGENCY UPLOAD ERROR: " + error);
                        }
                    }
            );

        } catch (Exception e) {
            Log.e(
                    TAG,
                    "Could not prepare emergency upload: " + e.getMessage(),
                    e
            );
        }
    }

    // ---------------------------------------------------------
    // NULL-SAFE JSON HELPERS
    // ---------------------------------------------------------

    private Object getNullableNumber(JSONObject data, String key) {
        if (data == null || !data.has(key) || data.isNull(key)) {
            return JSONObject.NULL;
        }

        return data.optDouble(key);
    }

    private Object getNullableInteger(JSONObject data, String key) {
        if (data == null || !data.has(key) || data.isNull(key)) {
            return JSONObject.NULL;
        }

        return data.optInt(key);
    }

    // ---------------------------------------------------------
    // SENSOR DATABASE UPLOAD
    // ---------------------------------------------------------

    private void uploadSensorData(JSONObject liveData) {
        if (authToken == null || authToken.isEmpty()) {
            Log.e(TAG, "Upload skipped: authentication token is missing.");
            return;
        }

        long currentTime = SystemClock.elapsedRealtime();

        if (currentTime - lastUploadTime < UPLOAD_INTERVAL) {
            return;
        }

        try {
            JSONObject uploadData = new JSONObject();

            uploadData.put(
                    "temperature",
                    liveData.optDouble("temperature", 0)
            );
            uploadData.put(
                    "humidity",
                    liveData.optDouble("humidity", 0)
            );
            uploadData.put(
                    "heat_index",
                    liveData.optDouble("heat_index", 0)
            );
            uploadData.put(
                    "uv_index",
                    liveData.optDouble("uv_index", 0)
            );
            uploadData.put(
                    "uv_dose",
                    liveData.optDouble("uv_dose", 0)
            );
            uploadData.put(
                    "heart_rate",
                    liveData.optDouble("heart_rate", 0)
            );

            uploadData.put(
                    "activity_type",
                    liveData.optString("activity_type", "UNKNOWN")
            );

            uploadData.put(
                    "in_shade",
                    liveData.optBoolean("in_shade", false) ? 1 : 0
            );

            uploadData.put(
                    "sensor_covered",
                    liveData.optBoolean("sensor_covered", false) ? 1 : 0
            );

            uploadData.put(
                    "heat_level",
                    liveData.optInt("heat_level", 0)
            );
            uploadData.put(
                    "uv_level",
                    liveData.optInt("uv_level", 0)
            );
            uploadData.put(
                    "strain_score",
                    liveData.optInt("strain_score", 0)
            );

            Log.d(TAG, "Uploading sensor reading: " + uploadData);

            apiClient.saveReading(
                    uploadData,
                    authToken,
                    new ApiClient.ApiCallback() {
                        @Override
                        public void onSuccess(String response) {
                            try {
                                JSONObject result = new JSONObject(response);

                                if (result.optBoolean("success")) {
                                    int readingId =
                                            result.optInt("reading_id", -1);

                                    Log.d(
                                            TAG,
                                            "UPLOAD SUCCESS. Reading ID: "
                                                    + readingId
                                    );

                                    lastUploadTime =
                                            SystemClock.elapsedRealtime();
                                } else {
                                    Log.e(
                                            TAG,
                                            "UPLOAD FAILED: "
                                                    + result.optString(
                                                    "message",
                                                    response
                                            )
                                    );
                                }
                            } catch (Exception e) {
                                Log.e(
                                        TAG,
                                        "Invalid upload response: " + response,
                                        e
                                );
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "UPLOAD ERROR: " + error);
                        }
                    }
            );

        } catch (Exception e) {
            Log.e(
                    TAG,
                    "Could not prepare sensor upload: " + e.getMessage(),
                    e
            );
        }
    }

    // ---------------------------------------------------------
    // DISCONNECT DEVICE
    // ---------------------------------------------------------

    public void disconnectDevice() {
        if (bluetoothConnection != null) {
            bluetoothConnection.disconnect();
        }

        deviceConnected = false;
        latestSensorData = null;

        highestUV = 0;
        highestHeat = 0;

        HomeFragment currentHome = getCurrentHomeFragment();

        if (currentHome != null) {
            currentHome.resetSensorDisplay();

            currentHome.updateConnectionStatus(
                    "Offline",
                    "Device disconnected",
                    false
            );
        }
    }

    // ---------------------------------------------------------
    // STOP EMERGENCY COUNTDOWN
    // ---------------------------------------------------------

    private void stopEmergencyCountdown() {
        if (emergencyCountdownRunnable != null) {
            emergencyHandler.removeCallbacks(
                    emergencyCountdownRunnable
            );

            emergencyCountdownRunnable = null;
        }
    }

    // ---------------------------------------------------------
    // ACTIVITY CLEANUP
    // ---------------------------------------------------------

    @Override
    protected void onDestroy() {
        stopEmergencyCountdown();

        dismissEmergencyPrompt();
        dismissConfirmedEmergencyDialog();

        if (sunscreenTimerRunnable != null) {
            sunscreenHandler.removeCallbacks(
                    sunscreenTimerRunnable
            );
        }

        if (locationTimeoutRunnable != null) {
            locationHandler.removeCallbacks(locationTimeoutRunnable);
            locationTimeoutRunnable = null;
        }

        if (locationManager != null &&
                emergencyLocationListener != null) {
            try {
                locationManager.removeUpdates(emergencyLocationListener);
            } catch (SecurityException e) {
                Log.w(TAG, "Unable to stop location updates.", e);
            }
        }

        emergencyLocationListener = null;
        pendingLocationEmergencyEvent = null;

        if (bluetoothScanner != null) {
            bluetoothScanner.stopScan();
        }

        if (bluetoothConnection != null) {
            bluetoothConnection.disconnect();
        }

        if (apiClient != null) {
            apiClient.shutdown();
        }

        super.onDestroy();
    }
}
