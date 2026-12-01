
package com.example.sunsense;

import android.Manifest;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import org.json.JSONObject;

import java.util.Locale;

import com.example.sunsense.network.ApiClient;

public class HomeFragment extends Fragment {

    // ==========================================
    // CONSTANTS
    // ==========================================

    private static final String FORECAST_TAG = "SaferTimesForecast";
    private static final String SUNSCREEN_TAG = "SunSenseSunscreen";

    private static final int LOCATION_PERMISSION_REQUEST = 501;

    private static final long LOCATION_TIMEOUT = 15000L;

    private static final long LOCATION_MAX_AGE =
            2 * 60 * 60 * 1000L;

    // UV dose limit is based on the skin type selected in Settings.
    // Keep the default at 250 J/m² (Fair) if no valid selection is saved.
    private static final String SETTINGS_PREFS = "SunSenseSettings";
    private static final String SKIN_TYPE_KEY = "skin_type";
    private static final double DEFAULT_DAILY_UV_LIMIT = 250.0;

    // ==========================================
    // LOCATION / FORECAST
    // ==========================================

    private LocationManager locationManager;
    private LocationListener forecastLocationListener;

    private Handler forecastHandler;
    private Runnable locationTimeoutRunnable;

    private boolean locationRequestActive = false;
    private boolean forecastLoading = false;

    // ==========================================
    // TEXT VIEWS
    // ==========================================

    private TextView txtWelcomeName;
    private TextView txtAvatarInitial;

    private TextView txtBluetoothStatus;
    private TextView txtDeviceStatus;

    private TextView txtTemperature;
    private TextView txtHumidity;
    private TextView txtHeatIndex;
    private TextView txtUVIndex;
    private TextView txtHeartRate;
    private TextView txtStrainScore;
    private TextView txtActivity;

    private TextView txtWristMode;
    private TextView txtStrapMode;

    private TextView txtOverallRisk;
    private TextView txtRiskDescription;

    private TextView txtHeatLevel;
    private TextView txtUVLevel;

    private TextView txtHeatLevelNumber;
    private TextView txtUVLevelNumber;

    private TextView txtUVPercentage;
    private TextView txtUVDose;
    private TextView txtUVRemaining;

    private TextView txtOutdoorTime;
    private TextView txtTodayUVDose;
    private TextView txtHighestUV;
    private TextView txtHighestHeat;
    private TextView txtSaferTimesPreview;
    private TextView txtForecastHeat;
    private TextView txtForecastHeatRisk;
    private TextView txtForecastUV;
    private TextView txtForecastUVRisk;
    private TextView txtMorningSaferTime;
    private TextView txtAfternoonSaferTime;

    // ==========================================
    // OTHER VIEWS / DATA
    // ==========================================

    private View uvRing;

    private Button btnScan;
    private Button btnDisconnect;

    private JSONObject latestData;

    private boolean lastButtonConnectedState = false;

    // ==========================================
    // SUNSCREEN REMINDER
    // ==========================================

    private TextView txtSunscreenStatus;
    private TextView txtSunscreenCountdown;
    private Button btnAppliedSunscreen;

    public HomeFragment() {
        // Required empty constructor.
    }

    // ==========================================
    // CREATE VIEW
    // ==========================================

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {

        View view = inflater.inflate(
                R.layout.fragment_home,
                container,
                false
        );

        initializeViews(view);
        initializeButtons();

        resetSensorDisplay();

        if (latestData != null) {

            updateSensorData(latestData);

        } else if (getActivity() instanceof MainActivity) {

            JSONObject savedData =
                    ((MainActivity) requireActivity())
                            .getLatestSensorData();

            if (savedData != null) {
                updateSensorData(savedData);
            }
        }

        // Restore the latest sunscreen event when Home is opened.
        if (getActivity() instanceof MainActivity) {

            JSONObject sunscreenEvent =
                    ((MainActivity) requireActivity())
                            .getLatestSunscreenEvent();

            if (sunscreenEvent != null) {
                updateSunscreenStatus(sunscreenEvent);
            }
        }

        // Load the forecast after all dashboard views are initialized.
        loadSaferTimesForecast();

        return view;
    }

    // ==========================================
    // INITIALIZE VIEWS
    // ==========================================

    private void initializeViews(View view) {

        txtSunscreenStatus =
                view.findViewById(R.id.txtSunscreenStatus);

        txtSunscreenCountdown =
                view.findViewById(R.id.txtSunscreenCountdown);

        btnAppliedSunscreen =
                view.findViewById(R.id.btnAppliedSunscreen);

        initializeSunscreenReminder();

        txtForecastHeat = view.findViewById(R.id.txtForecastHeat);
        txtForecastHeatRisk = view.findViewById(R.id.txtForecastHeatRisk);

        txtForecastUV = view.findViewById(R.id.txtForecastUV);
        txtForecastUVRisk = view.findViewById(R.id.txtForecastUVRisk);

        txtMorningSaferTime =
                view.findViewById(R.id.txtMorningSaferTime);

        txtAfternoonSaferTime =
                view.findViewById(R.id.txtAfternoonSaferTime);

        txtWelcomeName = view.findViewById(R.id.txtWelcomeName);
        txtAvatarInitial = view.findViewById(R.id.txtAvatarInitial);

        txtBluetoothStatus = view.findViewById(R.id.txtBluetoothStatus);
        txtDeviceStatus = view.findViewById(R.id.txtDeviceStatus);

        txtTemperature = view.findViewById(R.id.txtTemperature);
        txtHumidity = view.findViewById(R.id.txtHumidity);
        txtHeatIndex = view.findViewById(R.id.txtHeatIndex);
        txtUVIndex = view.findViewById(R.id.txtUVIndex);
        txtHeartRate = view.findViewById(R.id.txtHeartRate);
        txtStrainScore = view.findViewById(R.id.txtStrainScore);
        txtActivity = view.findViewById(R.id.txtActivity);

        txtWristMode = view.findViewById(R.id.txtWristMode);
        txtStrapMode = view.findViewById(R.id.txtStrapMode);

        txtOverallRisk = view.findViewById(R.id.txtOverallRisk);
        txtRiskDescription = view.findViewById(R.id.txtRiskDescription);

        txtHeatLevel = view.findViewById(R.id.txtHeatLevel);
        txtUVLevel = view.findViewById(R.id.txtUVLevel);

        txtHeatLevelNumber =
                view.findViewById(R.id.txtHeatLevelNumber);

        txtUVLevelNumber =
                view.findViewById(R.id.txtUVLevelNumber);

        txtUVPercentage = view.findViewById(R.id.txtUVPercentage);
        txtUVDose = view.findViewById(R.id.txtUVDose);
        txtUVRemaining = view.findViewById(R.id.txtUVRemaining);

        txtOutdoorTime = view.findViewById(R.id.txtOutdoorTime);
        txtTodayUVDose = view.findViewById(R.id.txtTodayUVDose);
        txtHighestUV = view.findViewById(R.id.txtHighestUV);
        txtHighestHeat = view.findViewById(R.id.txtHighestHeat);

        txtSaferTimesPreview =
                view.findViewById(R.id.txtSaferTimesPreview);

        btnScan = view.findViewById(R.id.btnScan);
        btnDisconnect = view.findViewById(R.id.btnDisconnect);

        uvRing = txtUVPercentage.getParent() instanceof View
                ? (View) txtUVPercentage.getParent()
                : null;

        loadWelcomeName();
    }

    // ==========================================
    // WELCOME NAME
    // ==========================================

    private void loadWelcomeName() {

        if (!isAdded()) {
            return;
        }

        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(
                        "SunSenseSession",
                        Context.MODE_PRIVATE
                );

        String name = prefs.getString("full_name", "");

        if (name == null || name.trim().isEmpty()) {

            String email = prefs.getString("email", "");

            if (email != null && email.contains("@")) {
                name = email.substring(0, email.indexOf("@"));
            } else {
                name = "User";
            }
        }

        name = name.trim();

        if (name.isEmpty()) {
            name = "User";
        }

        String[] nameParts = name.split("\\s+");
        String firstName = nameParts[0];

        txtWelcomeName.setText(firstName + "!");

        txtAvatarInitial.setText(
                firstName.substring(0, 1)
                        .toUpperCase(Locale.getDefault())
        );
    }

    // ==========================================
    // DEVICE BUTTONS
    // ==========================================

    private void initializeButtons() {

        btnScan.setOnClickListener(v -> {

            if (getActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).checkPermissions();
            }
        });

        btnDisconnect.setOnClickListener(v -> {

            if (getActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).disconnectDevice();
            }
        });

        updateDeviceButtonStyles(false, false);
    }

    private void updateDeviceButtonStyles(
            boolean connected,
            boolean animate) {

        if (btnScan == null || btnDisconnect == null) {
            return;
        }

        int activeColor = Color.parseColor("#7957D5");
        int inactiveColor = Color.parseColor("#2C2F33");

        int activeText = Color.WHITE;
        int inactiveText = Color.parseColor("#B7B7BD");

        int connectBackground = connected
                ? inactiveColor
                : activeColor;

        int disconnectBackground = connected
                ? activeColor
                : inactiveColor;

        int connectText = connected
                ? inactiveText
                : activeText;

        int disconnectText = connected
                ? activeText
                : inactiveText;

        if (animate) {

            animateButtonColor(
                    btnScan,
                    connectBackground,
                    connectText
            );

            animateButtonColor(
                    btnDisconnect,
                    disconnectBackground,
                    disconnectText
            );

        } else {

            btnScan.setBackgroundTintList(
                    ColorStateList.valueOf(connectBackground)
            );

            btnScan.setTextColor(connectText);

            btnDisconnect.setBackgroundTintList(
                    ColorStateList.valueOf(disconnectBackground)
            );

            btnDisconnect.setTextColor(disconnectText);
        }
    }

    private void animateButtonColor(
            Button button,
            int targetBackground,
            int targetText) {

        int startBackground = button.getBackgroundTintList() != null
                ? button.getBackgroundTintList().getDefaultColor()
                : Color.parseColor("#2C2F33");

        int startText = button.getCurrentTextColor();

        ValueAnimator backgroundAnimator = ValueAnimator.ofObject(
                new ArgbEvaluator(),
                startBackground,
                targetBackground
        );

        backgroundAnimator.setDuration(300);

        backgroundAnimator.addUpdateListener(animation -> {

            int color = (int) animation.getAnimatedValue();

            button.setBackgroundTintList(
                    ColorStateList.valueOf(color)
            );
        });

        backgroundAnimator.start();

        ValueAnimator textAnimator = ValueAnimator.ofObject(
                new ArgbEvaluator(),
                startText,
                targetText
        );

        textAnimator.setDuration(300);

        textAnimator.addUpdateListener(animation ->
                button.setTextColor(
                        (int) animation.getAnimatedValue()
                )
        );

        textAnimator.start();
    }

    // ==========================================
    // SENSOR DATA
    // ==========================================

    public void updateSensorData(JSONObject data) {

        if (data == null) {
            return;
        }

        latestData = data;

        if (getView() == null) {
            return;
        }

        displayOptionalNumber(
                data,
                "temperature",
                txtTemperature,
                "Temperature: %.1f °C"
        );

        displayOptionalNumber(
                data,
                "humidity",
                txtHumidity,
                "Humidity: %.1f%%"
        );

        displayOptionalNumber(
                data,
                "heat_index",
                txtHeatIndex,
                "%.1f °C"
        );

        displayOptionalNumber(
                data,
                "uv_index",
                txtUVIndex,
                "%.1f"
        );

        displayOptionalNumber(
                data,
                "strain_score",
                txtStrainScore,
                "Strain score: %.0f"
        );

        updateActivity(data);

        double uvDose = getOptionalNumber(data, "uv_dose");

        updateUVDoseDisplay(uvDose);

        if (hasNumber(data, "uv_dose")) {

            txtTodayUVDose.setText(
                    format("%.1f J/m²", uvDose)
            );

        } else {

            txtTodayUVDose.setText("-- J/m²");
        }

        boolean hasHeatLevel = hasNumber(data, "heat_level");
        boolean hasUVLevel = hasNumber(data, "uv_level");

        int heatLevel = getOptionalInteger(data, "heat_level");
        int uvLevel = getOptionalInteger(data, "uv_level");

        txtHeatLevel.setText(
                hasHeatLevel
                        ? getRiskLabel(heatLevel)
                        : "Awaiting data"
        );

        txtUVLevel.setText(
                hasUVLevel
                        ? getRiskLabel(uvLevel)
                        : "Awaiting data"
        );

        txtHeatLevelNumber.setText(
                hasHeatLevel
                        ? "Level: " + heatLevel
                        : "Level: --"
        );

        txtUVLevelNumber.setText(
                hasUVLevel
                        ? "Level: " + uvLevel
                        : "Level: --"
        );

        String mode = data.optString("mode", "unknown")
                .trim()
                .toLowerCase(Locale.ROOT);

        double heartRate = getOptionalNumber(data, "heart_rate");

        updateDeviceMode(
                mode,
                heartRate,
                hasNumber(data, "heart_rate")
        );

        if (hasHeatLevel && hasUVLevel) {

            updateOverallRisk(heatLevel, uvLevel);

        } else {

            txtOverallRisk.setText("Awaiting sensor data");
            txtOverallRisk.setTextColor(Color.WHITE);

            txtRiskDescription.setText(
                    "Waiting for heat and UV exposure readings."
            );
        }
    }

    private void updateActivity(JSONObject data) {

        if (data == null
                || !data.has("activity_type")
                || data.isNull("activity_type")) {

            txtActivity.setText("Awaiting activity data");
            return;
        }

        String activity = data.optString("activity_type", "").trim();

        if (activity.isEmpty()
                || activity.equalsIgnoreCase("unknown")
                || activity.equalsIgnoreCase("null")) {

            txtActivity.setText("Awaiting activity data");
            return;
        }

        activity = activity.replace("_", " ")
                .toLowerCase(Locale.getDefault());

        String[] words = activity.split("\\s+");

        StringBuilder formattedActivity = new StringBuilder();

        for (String word : words) {

            if (word.isEmpty()) {
                continue;
            }

            if (formattedActivity.length() > 0) {
                formattedActivity.append(" ");
            }

            formattedActivity.append(
                    word.substring(0, 1)
                            .toUpperCase(Locale.getDefault())
            );

            if (word.length() > 1) {
                formattedActivity.append(word.substring(1));
            }
        }

        txtActivity.setText(formattedActivity.toString());
    }

    private void displayOptionalNumber(
            JSONObject data,
            String key,
            TextView target,
            String numberFormat) {

        if (hasNumber(data, key)) {

            target.setText(
                    format(numberFormat, getOptionalNumber(data, key))
            );

        } else {

            if ("temperature".equals(key)) {
                target.setText("Temperature: -- °C");

            } else if ("humidity".equals(key)) {
                target.setText("Humidity: --%");

            } else if ("heat_index".equals(key)) {
                target.setText("-- °C");

            } else if ("uv_index".equals(key)) {
                target.setText("--");

            } else if ("strain_score".equals(key)) {
                target.setText("Strain score: --");
            }
        }
    }

    // ==========================================
    // WRIST / STRAP MODE
    // ==========================================

    private void updateDeviceMode(
            String mode,
            double heartRate,
            boolean hasHeartRate) {

        int activeText = Color.parseColor("#B7A0FF");
        int inactiveText = Color.parseColor("#85858E");

        int activeBackground = Color.parseColor("#3A2D60");
        int inactiveBackground = Color.parseColor("#2C2F33");

        boolean wristMode = "wrist".equals(mode);
        boolean strapMode = "strap".equals(mode);

        if (wristMode) {

            txtWristMode.setText("WRIST");
            txtWristMode.setTextColor(activeText);

            setModeBackground(txtWristMode, activeBackground);

            txtStrapMode.setText("STRAP");
            txtStrapMode.setTextColor(inactiveText);

            setModeBackground(txtStrapMode, inactiveBackground);

            if (hasHeartRate && heartRate > 0) {

                txtHeartRate.setText(
                        format("Heart rate: %.0f BPM", heartRate)
                );

            } else {

                txtHeartRate.setText("Heart rate: -- BPM");
            }

        } else if (strapMode) {

            txtWristMode.setText("WRIST");
            txtWristMode.setTextColor(inactiveText);

            setModeBackground(txtWristMode, inactiveBackground);

            txtStrapMode.setText("STRAP");
            txtStrapMode.setTextColor(activeText);

            setModeBackground(txtStrapMode, activeBackground);

            txtHeartRate.setText("Heart rate: N/A");

        } else {

            txtWristMode.setText("WRIST");
            txtWristMode.setTextColor(inactiveText);

            setModeBackground(txtWristMode, inactiveBackground);

            txtStrapMode.setText("STRAP");
            txtStrapMode.setTextColor(inactiveText);

            setModeBackground(txtStrapMode, inactiveBackground);

            txtHeartRate.setText("Heart rate: -- BPM");
        }
    }

    private void setModeBackground(TextView textView, int color) {

        GradientDrawable background = new GradientDrawable();

        background.setShape(GradientDrawable.RECTANGLE);
        background.setCornerRadius(dp(9));
        background.setColor(color);

        background.setStroke(
                dp(1),
                Color.parseColor("#414348")
        );

        textView.setBackground(background);
    }

    // ==========================================
    // UV DOSE TRACKER
    // ==========================================

    private void updateUVDoseDisplay(double uvDose) {

        if (txtUVPercentage == null) {
            return;
        }

        if (uvDose < 0) {
            uvDose = 0;
        }

        double dailyUvLimit = getDailyUvLimit();

        double percentage = (uvDose / dailyUvLimit) * 100.0;

        double remaining = Math.max(
                0,
                dailyUvLimit - uvDose
        );

        txtUVDose.setText(format("%.1f J/m²", uvDose));

        txtUVRemaining.setText(
                format("%.1f J/m²", remaining)
        );

        txtUVPercentage.setText(
                format("%.0f%%", percentage)
        );

        int ringColor;

        if (percentage >= 100) {

            ringColor = Color.parseColor("#E34D59");

        } else if (percentage >= 75) {

            ringColor = Color.parseColor("#F28B55");

        } else if (percentage >= 40) {

            ringColor = Color.parseColor("#F28BAF");

        } else {

            ringColor = Color.parseColor("#A78BFA");
        }

        if (uvRing != null) {

            GradientDrawable ring = new GradientDrawable();

            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(Color.parseColor("#25282B"));
            ring.setStroke(dp(10), ringColor);

            uvRing.setBackground(ring);
        }

        txtUVPercentage.setTextColor(ringColor);
    }

    /**
     * Reads the currently selected skin type from Settings and returns
     * its corresponding daily UV dose limit in J/m².
     *
     * Settings uses skin_type values 1 through 6:
     * 1 = Very fair, 2 = Fair, 3 = Medium, 4 = Olive,
     * 5 = Brown, 6 = Dark brown.
     */
    private double getDailyUvLimit() {

        if (!isAdded()) {
            return DEFAULT_DAILY_UV_LIMIT;
        }

        SharedPreferences prefs = requireContext().getSharedPreferences(
                SETTINGS_PREFS,
                Context.MODE_PRIVATE
        );

        int skinType = 2;
        Object savedValue = prefs.getAll().get(SKIN_TYPE_KEY);

        if (savedValue instanceof Number) {
            skinType = ((Number) savedValue).intValue();
        } else if (savedValue != null) {
            try {
                skinType = Integer.parseInt(savedValue.toString().trim());
            } catch (NumberFormatException e) {
                Log.w("SunSenseUV", "Invalid saved skin type; using Fair.", e);
            }
        }

        switch (skinType) {
            case 1:
                return 200.0;
            case 2:
                return 250.0;
            case 3:
                return 300.0;
            case 4:
                return 450.0;
            case 5:
                return 600.0;
            case 6:
                return 1000.0;
            default:
                Log.w("SunSenseUV", "Unknown skin type " + skinType + "; using Fair.");
                return DEFAULT_DAILY_UV_LIMIT;
        }
    }

    // ==========================================
    // OVERALL EXPOSURE RISK
    // ==========================================

    private void updateOverallRisk(int heatLevel, int uvLevel) {

        int overallLevel = Math.max(heatLevel, uvLevel);

        String risk;
        String description;
        int color;

        switch (overallLevel) {

            case 0:
            case 1:

                risk = "NORMAL";

                description =
                        "Current exposure conditions are within the normal range.";

                color = Color.parseColor("#6EE49A");
                break;

            case 2:

                risk = "CAUTION";

                description =
                        "Stay aware of heat and UV exposure. Take preventive measures.";

                color = Color.parseColor("#FFD166");
                break;

            case 3:

                risk = "WARNING";

                description =
                        "Exposure risk is elevated. Consider taking a break or seeking shade.";

                color = Color.parseColor("#F28B55");
                break;

            default:

                risk = "DANGER";

                description =
                        "High exposure risk. Move to a safer environment.";

                color = Color.parseColor("#E34D59");
                break;
        }

        txtOverallRisk.setText(risk);
        txtOverallRisk.setTextColor(color);
        txtRiskDescription.setText(description);
    }

    private String getRiskLabel(int level) {

        switch (level) {

            case 0:
            case 1:
                return "Normal";

            case 2:
                return "Caution";

            case 3:
                return "Warning";

            default:
                return "Danger";
        }
    }

    // ==========================================
    // SAFER TIMES FORECAST
    // ==========================================

    private void loadSaferTimesForecast() {

        if (!isAdded()
                || txtSaferTimesPreview == null
                || forecastLoading
                || locationRequestActive) {

            return;
        }

        boolean finePermission =
                ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        boolean coarsePermission =
                ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        if (!finePermission && !coarsePermission) {

            txtSaferTimesPreview.setText(
                    "Location permission is needed to show today's safer outdoor times."
            );

            requestPermissions(
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST
            );

            return;
        }

        getForecastLocation();
    }

    private void getForecastLocation() {

        if (!isAdded()) {
            return;
        }

        locationManager = (LocationManager)
                requireContext().getSystemService(
                        Context.LOCATION_SERVICE
                );

        if (locationManager == null) {

            txtSaferTimesPreview.setText(
                    "Location service is unavailable."
            );

            return;
        }

        boolean finePermission =
                ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        boolean coarsePermission =
                ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED;

        if (!finePermission && !coarsePermission) {

            txtSaferTimesPreview.setText(
                    "Location permission is required."
            );

            return;
        }

        try {

            Location bestLocation = null;

            if (locationManager.isProviderEnabled(
                    LocationManager.GPS_PROVIDER)) {

                Location gpsLocation =
                        locationManager.getLastKnownLocation(
                                LocationManager.GPS_PROVIDER
                        );

                bestLocation = chooseBetterLocation(
                        bestLocation,
                        gpsLocation
                );
            }

            if (locationManager.isProviderEnabled(
                    LocationManager.NETWORK_PROVIDER)) {

                Location networkLocation =
                        locationManager.getLastKnownLocation(
                                LocationManager.NETWORK_PROVIDER
                        );

                bestLocation = chooseBetterLocation(
                        bestLocation,
                        networkLocation
                );
            }

            if (bestLocation != null
                    && System.currentTimeMillis()
                    - bestLocation.getTime() < LOCATION_MAX_AGE) {

                Log.d(
                        FORECAST_TAG,
                        "Using cached location: "
                                + bestLocation.getLatitude()
                                + ", "
                                + bestLocation.getLongitude()
                );

                requestWeatherForecast(
                        bestLocation.getLatitude(),
                        bestLocation.getLongitude()
                );

                return;
            }

            requestOneLocationUpdate();

        } catch (SecurityException | IllegalArgumentException e) {

            Log.e(
                    FORECAST_TAG,
                    "Error accessing location.",
                    e
            );

            txtSaferTimesPreview.setText(
                    "Unable to access your phone's location."
            );
        }
    }

    private Location chooseBetterLocation(
            Location current,
            Location candidate) {

        if (candidate == null) {
            return current;
        }

        if (current == null) {
            return candidate;
        }

        return candidate.getTime() > current.getTime()
                ? candidate
                : current;
    }

    // ==========================================
    // REQUEST LOCATION WITH TIMEOUT
    // ==========================================

    private void requestOneLocationUpdate() {

        if (!isAdded()
                || locationManager == null
                || locationRequestActive) {

            return;
        }

        forecastLoading = true;
        locationRequestActive = true;

        forecastHandler = new Handler(Looper.getMainLooper());

        txtSaferTimesPreview.setText(
                "Getting your location for today's forecast..."
        );

        Log.d(
                FORECAST_TAG,
                "Starting location request."
        );

        forecastLocationListener = new LocationListener() {

            @Override
            public void onLocationChanged(
                    @NonNull Location location) {

                if (!locationRequestActive) {
                    return;
                }

                Log.d(
                        FORECAST_TAG,
                        "Location received: "
                                + location.getLatitude()
                                + ", "
                                + location.getLongitude()
                );

                stopForecastLocationUpdates();

                if (!isAdded()) {
                    return;
                }

                requestWeatherForecast(
                        location.getLatitude(),
                        location.getLongitude()
                );
            }

            @Override
            public void onProviderDisabled(
                    @NonNull String provider) {

                Log.w(
                        FORECAST_TAG,
                        "Location provider disabled: " + provider
                );
            }

            @Override
            public void onProviderEnabled(
                    @NonNull String provider) {

                Log.d(
                        FORECAST_TAG,
                        "Location provider enabled: " + provider
                );
            }

            @Override
            public void onStatusChanged(
                    String provider,
                    int status,
                    Bundle extras) {
                // Not needed for this forecast request.
            }
        };

        locationTimeoutRunnable = () -> {

            if (!locationRequestActive) {
                return;
            }

            Log.e(
                    FORECAST_TAG,
                    "Location request timed out after 15 seconds."
            );

            stopForecastLocationUpdates();

            forecastLoading = false;

            if (isAdded() && txtSaferTimesPreview != null) {

                txtSaferTimesPreview.setText(
                        "Unable to get your location. Check that Location is enabled, then try again."
                );
            }
        };

        forecastHandler.postDelayed(
                locationTimeoutRunnable,
                LOCATION_TIMEOUT
        );

        try {

            boolean requested = false;

            if (locationManager.isProviderEnabled(
                    LocationManager.GPS_PROVIDER)) {

                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        1000L,
                        0f,
                        forecastLocationListener,
                        Looper.getMainLooper()
                );

                requested = true;

                Log.d(
                        FORECAST_TAG,
                        "GPS location request started."
                );
            }

            if (locationManager.isProviderEnabled(
                    LocationManager.NETWORK_PROVIDER)) {

                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        1000L,
                        0f,
                        forecastLocationListener,
                        Looper.getMainLooper()
                );

                requested = true;

                Log.d(
                        FORECAST_TAG,
                        "Network location request started."
                );
            }

            if (!requested) {

                Log.e(
                        FORECAST_TAG,
                        "No location provider is enabled."
                );

                stopForecastLocationUpdates();

                forecastLoading = false;

                txtSaferTimesPreview.setText(
                        "Please enable Location on your phone."
                );
            }

        } catch (SecurityException | IllegalArgumentException e) {

            Log.e(
                    FORECAST_TAG,
                    "Could not start location updates.",
                    e
            );

            stopForecastLocationUpdates();

            forecastLoading = false;

            if (isAdded()) {

                txtSaferTimesPreview.setText(
                        "Unable to get your current location."
                );
            }
        }
    }

    // ==========================================
    // STOP LOCATION UPDATES
    // ==========================================

    private void stopForecastLocationUpdates() {

        locationRequestActive = false;

        if (forecastHandler != null
                && locationTimeoutRunnable != null) {

            forecastHandler.removeCallbacks(
                    locationTimeoutRunnable
            );
        }

        if (locationManager != null
                && forecastLocationListener != null) {

            try {

                locationManager.removeUpdates(
                        forecastLocationListener
                );

            } catch (SecurityException e) {

                Log.e(
                        FORECAST_TAG,
                        "Could not remove location updates.",
                        e
                );
            }
        }

        forecastLocationListener = null;
        locationTimeoutRunnable = null;
    }

    // ==========================================
    // OPEN-METEO FORECAST REQUEST
    // ==========================================

    private void requestWeatherForecast(
            double latitude,
            double longitude) {

        if (!isAdded()) {
            return;
        }

        forecastLoading = true;

        txtSaferTimesPreview.setText("Loading today's forecast...");

        txtForecastHeat.setText("-- °C");
        txtForecastHeatRisk.setText("Loading...");

        txtForecastUV.setText("--");
        txtForecastUVRisk.setText("Loading...");

        txtMorningSaferTime.setText("Loading...");
        txtAfternoonSaferTime.setText("Loading...");

        SaferTimesForecast.fetch(
                latitude,
                longitude,
                new SaferTimesForecast.Callback() {

                    @Override
                    public void onResult(String result) {

                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        forecastLoading = false;

                        try {
                            JSONObject forecast = new JSONObject(result);

                            txtForecastHeat.setText(
                                    forecast.optString("heat", "-- °C")
                            );

                            txtForecastHeatRisk.setText(
                                    forecast.optString("heatRisk", "Unavailable")
                                            + " • Level "
                                            + forecast.optInt("heatLevel", 0)
                            );

                            txtForecastUV.setText(
                                    forecast.optString("uv", "--")
                            );

                            txtForecastUVRisk.setText(
                                    forecast.optString("uvRisk", "Unavailable")
                                            + " • Level "
                                            + forecast.optInt("uvLevel", 0)
                            );

                            txtMorningSaferTime.setText(
                                    forecast.optString(
                                            "morning",
                                            "Unavailable"
                                    )
                            );

                            txtAfternoonSaferTime.setText(
                                    forecast.optString(
                                            "afternoon",
                                            "Unavailable"
                                    )
                            );

                            txtSaferTimesPreview.setText(
                                    forecast.optString(
                                            "summary",
                                            "Forecast loaded."
                                    )
                            );

                            Log.d(
                                    FORECAST_TAG,
                                    "Heat, UV, morning and afternoon forecast updated."
                            );

                        } catch (Exception e) {

                            Log.e(
                                    FORECAST_TAG,
                                    "Could not parse forecast JSON.",
                                    e
                            );

                            showForecastError(
                                    "Could not read forecast information."
                            );
                        }
                    }

                    @Override
                    public void onError(String message) {

                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        forecastLoading = false;

                        Log.e(
                                FORECAST_TAG,
                                "Forecast error: " + message
                        );

                        showForecastError(message);
                    }
                }
        );
    }

    private void showForecastError(String message) {

        txtSaferTimesPreview.setText(
                "Today's forecast is unavailable.\n" + message
        );

        txtForecastHeat.setText("-- °C");
        txtForecastHeatRisk.setText("Unavailable");

        txtForecastUV.setText("--");
        txtForecastUVRisk.setText("Unavailable");

        txtMorningSaferTime.setText("--");
        txtAfternoonSaferTime.setText("--");
    }

    // ==========================================
    // LOCATION PERMISSION RESULT
    // ==========================================

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == LOCATION_PERMISSION_REQUEST) {

            boolean granted = false;

            for (int result : grantResults) {

                if (result == PackageManager.PERMISSION_GRANTED) {
                    granted = true;
                    break;
                }
            }

            if (granted) {

                Log.d(
                        FORECAST_TAG,
                        "Location permission granted."
                );

                loadSaferTimesForecast();

            } else if (txtSaferTimesPreview != null) {

                txtSaferTimesPreview.setText(
                        "Location permission was denied. Enable it to see today's safer outdoor times."
                );
            }
        }
    }

    // ==========================================
    // JSON HELPERS
    // ==========================================

    private boolean hasNumber(
            JSONObject data,
            String key) {

        if (data == null
                || !data.has(key)
                || data.isNull(key)) {

            return false;
        }

        Object value = data.opt(key);

        if (value == null || value == JSONObject.NULL) {
            return false;
        }

        try {

            double number = Double.parseDouble(
                    value.toString()
            );

            return !Double.isNaN(number)
                    && !Double.isInfinite(number);

        } catch (NumberFormatException e) {

            return false;
        }
    }

    private double getOptionalNumber(
            JSONObject data,
            String key) {

        if (!hasNumber(data, key)) {
            return 0;
        }

        return data.optDouble(key, 0);
    }

    private int getOptionalInteger(
            JSONObject data,
            String key) {

        if (!hasNumber(data, key)) {
            return -1;
        }

        return data.optInt(key, -1);
    }

    private String format(
            String pattern,
            Object... values) {

        return String.format(
                Locale.getDefault(),
                pattern,
                values
        );
    }

    private int dp(float value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics()
                        .density + 0.5f
        );
    }

    // ==========================================
    // BLUETOOTH CONNECTION STATUS
    // ==========================================

    public void updateConnectionStatus(
            String status,
            String details,
            boolean connected) {

        if (getView() == null) {
            return;
        }

        txtBluetoothStatus.setText(
                connected ? "● Connected" : "● Offline"
        );

        txtBluetoothStatus.setTextColor(
                connected
                        ? Color.parseColor("#6EE49A")
                        : Color.parseColor("#F28BAF")
        );

        txtDeviceStatus.setText(
                details == null ? "" : details
        );

        if (lastButtonConnectedState != connected) {

            updateDeviceButtonStyles(
                    connected,
                    true
            );

            lastButtonConnectedState = connected;
        }
    }

    // ==========================================
    // DAILY HIGHS
    // ==========================================

    public void updateDailyHighs(
            double uv,
            double heat) {

        if (getView() == null) {
            return;
        }

        txtHighestUV.setText(
                Double.isNaN(uv)
                        ? "--"
                        : format("%.1f", uv)
        );

        txtHighestHeat.setText(
                Double.isNaN(heat)
                        ? "-- °C"
                        : format("%.1f °C", heat)
        );
    }

    // ==========================================
    // RESET SENSOR DISPLAY
    // ==========================================

    public void resetSensorDisplay() {

        if (txtTemperature == null) {
            return;
        }

        txtTemperature.setText("Temperature: -- °C");
        txtHumidity.setText("Humidity: --%");
        txtHeatIndex.setText("-- °C");
        txtUVIndex.setText("--");

        txtHeartRate.setText("Heart rate: -- BPM");
        txtStrainScore.setText("Strain score: --");
        txtActivity.setText("Awaiting activity data");

        updateDeviceMode(
                "unknown",
                0,
                false
        );

        txtHeatLevel.setText("Awaiting data");
        txtUVLevel.setText("Awaiting data");

        txtHeatLevelNumber.setText("Level: --");
        txtUVLevelNumber.setText("Level: --");

        txtOverallRisk.setText("Awaiting sensor data");
        txtOverallRisk.setTextColor(Color.WHITE);

        txtRiskDescription.setText(
                "Connect your SunSense device to view your exposure status."
        );

        txtUVPercentage.setText("--%");
        txtUVDose.setText("-- J/m²");
        txtUVRemaining.setText("-- J/m²");

        txtTodayUVDose.setText("-- J/m²");
        txtOutdoorTime.setText("--");
        txtHighestUV.setText("--");
        txtHighestHeat.setText("-- °C");

        // Forecast text is intentionally not reset here.

        if (uvRing != null) {

            GradientDrawable ring = new GradientDrawable();

            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(Color.parseColor("#25282B"));

            ring.setStroke(
                    dp(10),
                    Color.parseColor("#7957D5")
            );

            uvRing.setBackground(ring);
        }

        if (lastButtonConnectedState) {

            updateDeviceButtonStyles(false, true);

        } else {

            updateDeviceButtonStyles(false, false);
        }

        lastButtonConnectedState = false;
    }

    // ==========================================
    // SUNSCREEN REMINDER
    // ANDROID IS THE TIMER AUTHORITY
    // ESP32 ONLY CONTROLS THE REMINDER LED
    // ==========================================

    private void initializeSunscreenReminder() {

        if (btnAppliedSunscreen == null
                || txtSunscreenStatus == null
                || txtSunscreenCountdown == null) {

            return;
        }

        txtSunscreenStatus.setText(
                "Waiting for sunscreen timer."
        );

        txtSunscreenCountdown.setText("--:--");

        btnAppliedSunscreen.setText(
                "I Applied Sunscreen"
        );

        btnAppliedSunscreen.setEnabled(true);

        btnAppliedSunscreen.setOnClickListener(
                v -> startSunscreenTimer()
        );
    }

    // ==========================================
    // SEND TIMER REQUEST TO ESP32
    // ==========================================

    private void startSunscreenTimer() {

        if (!isAdded()) {
            return;
        }

        if (!(requireActivity() instanceof MainActivity)) {
            return;
        }

        MainActivity mainActivity =
                (MainActivity) requireActivity();

        // Start the existing Android-owned 60-second timer.
        mainActivity.startSunscreenTimer();

        txtSunscreenStatus.setText("Sunscreen timer running.");
        txtSunscreenCountdown.setText("01:00");

        btnAppliedSunscreen.setText("Sunscreen Timer Active");
        btnAppliedSunscreen.setEnabled(false);

        Log.d(SUNSCREEN_TAG, "ANDROID SUNSCREEN TIMER STARTED.");

        // Get the authenticated user's token.
        android.content.SharedPreferences preferences =
                requireContext().getSharedPreferences(
                        "SunSenseSession",
                        android.content.Context.MODE_PRIVATE
                );

        String token = preferences.getString("auth_token", null);

        if (token == null || token.trim().isEmpty()) {
            txtSunscreenStatus.setText(
                    "Timer running. Log in to save sunscreen records."
            );
            return;
        }

        // Save the sunscreen application once.
        ApiClient recordClient = new ApiClient();

        recordClient.saveSunscreenRecord(
                token,
                new ApiClient.ApiCallback() {

                    @Override
                    public void onSuccess(String response) {

                        recordClient.shutdown();

                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        try {
                            JSONObject result = new JSONObject(response);

                            if (result.optBoolean("success", false)) {

                                Log.d(
                                        SUNSCREEN_TAG,
                                        "Sunscreen application saved. ID: "
                                                + result.optLong("sunscreen_id")
                                );

                                txtSunscreenStatus.setText(
                                        "Application saved. Timer running."
                                );

                            } else {
                                txtSunscreenStatus.setText(
                                        "Timer running. Could not save application."
                                );
                            }

                        } catch (Exception e) {
                            Log.e(
                                    SUNSCREEN_TAG,
                                    "Invalid sunscreen response.",
                                    e
                            );
                        }
                    }

                    @Override
                    public void onError(String error) {

                        recordClient.shutdown();

                        Log.e(
                                SUNSCREEN_TAG,
                                "Sunscreen record error: " + error
                        );

                        if (!isAdded() || getView() == null) {
                            return;
                        }

                        txtSunscreenStatus.setText(
                                "Timer running. Application record could not be saved."
                        );
                    }
                }
        );
    }

    // ==========================================
    // RECEIVE SUNSCREEN EVENTS FROM ESP32
    // ==========================================

    public void updateSunscreenStatus(JSONObject event) {

        if (event == null || getView() == null) {
            return;
        }

        String type = event.optString("type", "");
        String status = event.optString("status", "");

        switch (type) {

            case "SUNSCREEN_STATUS":

                if ("RUNNING".equals(status)) {

                    int remainingSeconds = Math.max(
                            0,
                            event.optInt("remaining_seconds", 0)
                    );

                    int minutes = remainingSeconds / 60;
                    int seconds = remainingSeconds % 60;

                    txtSunscreenCountdown.setText(
                            String.format(
                                    Locale.getDefault(),
                                    "%02d:%02d",
                                    minutes,
                                    seconds
                            )
                    );

                    txtSunscreenStatus.setText(
                            "Sunscreen timer running."
                    );

                    btnAppliedSunscreen.setText(
                            "Sunscreen Timer Active"
                    );

                    btnAppliedSunscreen.setEnabled(false);

                    Log.d(
                            SUNSCREEN_TAG,
                            "ESP32 countdown: "
                                    + remainingSeconds
                                    + " seconds."
                    );
                }

                break;

            case "SUNSCREEN_REMINDER":

                if ("TIME_EXPIRED".equals(status)) {

                    txtSunscreenCountdown.setText("00:00");

                    txtSunscreenStatus.setText(
                            "Time to reapply sunscreen!"
                    );

                    btnAppliedSunscreen.setText(
                            "I Applied Sunscreen"
                    );

                    btnAppliedSunscreen.setEnabled(true);

                    Log.d(
                            SUNSCREEN_TAG,
                            "Sunscreen timer expired."
                    );
                }

                break;

            case "SUNSCREEN_ACK":

                if ("DISMISSED".equals(status)) {

                    txtSunscreenStatus.setText(
                            "Sunscreen reminder dismissed."
                    );

                    txtSunscreenCountdown.setText("00:00");

                    btnAppliedSunscreen.setText(
                            "I Applied Sunscreen"
                    );

                    btnAppliedSunscreen.setEnabled(true);

                    Log.d(
                            SUNSCREEN_TAG,
                            "Sunscreen reminder dismissed by ESP32."
                    );
                }

                break;

            default:

                Log.d(
                        SUNSCREEN_TAG,
                        "Unknown sunscreen event: " + type
                );

                break;
        }
    }

    // ==========================================
    // SUNSCREEN CONNECTION ERROR
    // ==========================================

    public void updateSunscreenConnectionError(String message) {

        if (getView() == null) {
            return;
        }

        txtSunscreenStatus.setText(message);

        txtSunscreenCountdown.setText("--:--");

        btnAppliedSunscreen.setText(
                "I Applied Sunscreen"
        );

        btnAppliedSunscreen.setEnabled(true);
    }

    // ==========================================
    // REFRESH UV LIMIT WHEN RETURNING TO HOME
    // ==========================================

    @Override
    public void onResume() {
        super.onResume();

        if (getView() == null) {
            return;
        }

        // The selected skin type may have changed while Settings was open.
        // Recalculate the existing UV dose display using the latest dose.
        JSONObject data = latestData;

        if (data == null && getActivity() instanceof MainActivity) {
            data = ((MainActivity) requireActivity()).getLatestSensorData();
        }

        if (data != null) {
            updateUVDoseDisplay(getOptionalNumber(data, "uv_dose"));
        } else {
            updateUVDoseDisplay(0);
        }
    }

    // ==========================================
    // DESTROY VIEW / CLEANUP
    // ==========================================

    @Override
    public void onDestroyView() {

        stopForecastLocationUpdates();

        forecastLoading = false;

        locationManager = null;
        forecastHandler = null;

        super.onDestroyView();
    }
}
