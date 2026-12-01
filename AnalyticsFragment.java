package com.example.sunsense;

import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.sunsense.network.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.example.sunsense.network.ApiClient;

public class AnalyticsFragment extends Fragment {

    private static final String TAG = "SunSenseAnalytics";

    private static final int BORDER = Color.rgb(65, 67, 72);
    private static final int MUTED = Color.rgb(160, 160, 170);
    private static final int WHITE = Color.WHITE;
    private static final int PINK = Color.rgb(242, 139, 175);
    private static final int PURPLE = Color.rgb(167, 139, 250);
    private static final int UV_DOSE_COLOR = Color.rgb(231, 127, 169);

    private static final int NORMAL_COLOR = Color.rgb(110, 228, 78);
    private static final int CAUTION_COLOR = Color.rgb(255, 217, 61);
    private static final int WARNING_COLOR = Color.rgb(255, 165, 0);
    private static final int DANGER_COLOR = Color.rgb(255, 82, 82);

    private Button btnDaily;
    private Button btnWeekly;

    private View selectorIndicator;
    private FrameLayout selectorContainer;

    private TextView txtPeriodDescription;
    private TextView txtSelectedDates;

    private TextView txtAverageHeat;
    private TextView txtHighestUV;
    private TextView txtTotalUVDose;
    private TextView txtTotalUVDoseLabel;
    private TextView txtOutdoorDuration;

    private TextView txtTotalMonitoredTime;

    private TextView txtNormalTime;
    private TextView txtCautionTime;
    private TextView txtWarningTime;
    private TextView txtDangerTime;

    private TextView txtNormalPercent;
    private TextView txtCautionPercent;
    private TextView txtWarningPercent;
    private TextView txtDangerPercent;

    private ProgressBar progressNormal;
    private ProgressBar progressCaution;
    private ProgressBar progressWarning;
    private ProgressBar progressDanger;

    private TextView txtAverageHeartRate;
    private TextView txtHighestHeartRate;
    private TextView txtAverageStrain;

    private FrameLayout heatChartContainer;
    private FrameLayout uvChartContainer;
    private FrameLayout uvDoseChartContainer;
    private FrameLayout heartChartContainer;
    private FrameLayout strainChartContainer;

    private ApiClient apiClient;
    private String authToken;
    private String selectedPeriod = "daily";

    private final List<Reading> allReadings = new ArrayList<>();

    private static class Reading {
        long timestamp;
        double heatIndex;
        double uvIndex;
        double uvDose;
        double heartRate;
        double strain;
        int heatLevel;
        int uvLevel;
    }

    private static class ChartPoint {
        long timestamp;
        float value;

        ChartPoint(long timestamp, float value) {
            this.timestamp = timestamp;
            this.value = value;
        }
    }

    private static class DailyAverage {
        long timestamp;

        double heatTotal;
        double uvTotal;
        double heartTotal;
        double strainTotal;

        // Last cumulative UV Dose reading recorded for this day.
        double finalUVDose = -1;

        int heatCount;
        int uvCount;
        int heartCount;
        int strainCount;
    }

    public AnalyticsFragment() {
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull android.view.LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_analytics,
                container,
                false
        );
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        initializeViews(view);

        apiClient = new ApiClient();

        SharedPreferences preferences =
                requireContext().getSharedPreferences(
                        "SunSenseSession",
                        android.content.Context.MODE_PRIVATE
                );

        authToken = preferences.getString("auth_token", null);

        initializePeriodButtons();
        updatePeriodDisplay(false);
        refreshStoredSummaries();
        loadAnalytics();
    }

    private void refreshStoredSummaries() {

        if (apiClient == null
                || authToken == null
                || authToken.trim().isEmpty()) {
            return;
        }

        apiClient.generateDailySummary(
                authToken,
                new ApiClient.ApiCallback() {
                    @Override
                    public void onSuccess(String response) {
                        Log.d(TAG, "Daily summary refreshed: " + response);

                        if (!isAdded() || apiClient == null) return;

                        apiClient.generateWeeklySummary(
                                authToken,
                                new ApiClient.ApiCallback() {
                                    @Override
                                    public void onSuccess(String weeklyResponse) {
                                        Log.d(
                                                TAG,
                                                "Weekly summary refreshed: "
                                                        + weeklyResponse
                                        );
                                    }

                                    @Override
                                    public void onError(String error) {
                                        Log.e(
                                                TAG,
                                                "Weekly summary error: " + error
                                        );
                                    }
                                }
                        );
                    }

                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "Daily summary error: " + error);
                    }
                }
        );
    }

    private void initializeViews(View view) {

        btnDaily = view.findViewById(R.id.btnDaily);
        btnWeekly = view.findViewById(R.id.btnWeekly);

        selectorContainer = view.findViewById(R.id.selectorContainer);
        selectorIndicator = view.findViewById(R.id.selectorIndicator);

        txtPeriodDescription = view.findViewById(R.id.txtPeriodDescription);
        txtSelectedDates = view.findViewById(R.id.txtSelectedDates);

        txtAverageHeat = view.findViewById(R.id.txtAverageHeat);
        txtHighestUV = view.findViewById(R.id.txtHighestUV);
        txtTotalUVDose = view.findViewById(R.id.txtTotalUVDose);
        txtTotalUVDoseLabel = view.findViewById(R.id.txtTotalUVDoseLabel);
        txtOutdoorDuration = view.findViewById(R.id.txtOutdoorDuration);

        txtTotalMonitoredTime =
                view.findViewById(R.id.txtTotalMonitoredTime);

        txtNormalTime = view.findViewById(R.id.txtNormalTime);
        txtCautionTime = view.findViewById(R.id.txtCautionTime);
        txtWarningTime = view.findViewById(R.id.txtWarningTime);
        txtDangerTime = view.findViewById(R.id.txtDangerTime);

        txtNormalPercent = view.findViewById(R.id.txtNormalPercent);
        txtCautionPercent = view.findViewById(R.id.txtCautionPercent);
        txtWarningPercent = view.findViewById(R.id.txtWarningPercent);
        txtDangerPercent = view.findViewById(R.id.txtDangerPercent);

        progressNormal = view.findViewById(R.id.progressNormal);
        progressCaution = view.findViewById(R.id.progressCaution);
        progressWarning = view.findViewById(R.id.progressWarning);
        progressDanger = view.findViewById(R.id.progressDanger);

        txtAverageHeartRate = view.findViewById(R.id.txtAverageHeartRate);
        txtHighestHeartRate = view.findViewById(R.id.txtHighestHeartRate);
        txtAverageStrain = view.findViewById(R.id.txtAverageStrain);

        heatChartContainer = view.findViewById(R.id.heatChartContainer);
        uvChartContainer = view.findViewById(R.id.uvChartContainer);
        uvDoseChartContainer = view.findViewById(R.id.uvDoseChartContainer);
        heartChartContainer = view.findViewById(R.id.heartChartContainer);
        strainChartContainer = view.findViewById(R.id.strainChartContainer);

        progressNormal.setProgressTintList(
                ColorStateList.valueOf(NORMAL_COLOR)
        );
        progressCaution.setProgressTintList(
                ColorStateList.valueOf(CAUTION_COLOR)
        );
        progressWarning.setProgressTintList(
                ColorStateList.valueOf(WARNING_COLOR)
        );
        progressDanger.setProgressTintList(
                ColorStateList.valueOf(DANGER_COLOR)
        );
    }

    private void initializePeriodButtons() {

        btnDaily.setOnClickListener(v -> {
            if (!selectedPeriod.equals("daily")) {
                selectedPeriod = "daily";
                updatePeriodDisplay(true);
                displaySelectedPeriod();
            }
        });

        btnWeekly.setOnClickListener(v -> {
            if (!selectedPeriod.equals("weekly")) {
                selectedPeriod = "weekly";
                updatePeriodDisplay(true);
                displaySelectedPeriod();
            }
        });

        selectorContainer.post(() -> {
            positionIndicator(false);
            updateButtonAppearance();
        });
    }

    private void updatePeriodDisplay(boolean animate) {
        updateButtonAppearance();
        updateDateLabels();
        updateUVDoseLabel();
        positionIndicator(animate);
    }

    private void updateUVDoseLabel() {
        if (txtTotalUVDoseLabel == null) return;

        if ("weekly".equals(selectedPeriod)) {
            txtTotalUVDoseLabel.setText("Weekly UV Dose");
        } else {
            txtTotalUVDoseLabel.setText("Daily UV Dose");
        }
    }

    private void updateButtonAppearance() {

        if ("daily".equals(selectedPeriod)) {
            btnDaily.setTextColor(WHITE);
            btnWeekly.setTextColor(Color.parseColor("#85858E"));
        } else {
            btnDaily.setTextColor(Color.parseColor("#85858E"));
            btnWeekly.setTextColor(WHITE);
        }

        btnDaily.setBackgroundColor(Color.TRANSPARENT);
        btnWeekly.setBackgroundColor(Color.TRANSPARENT);

        btnDaily.setElevation(dpToPx(4));
        btnWeekly.setElevation(dpToPx(4));

        selectorIndicator.setElevation(dpToPx(1));
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    private void positionIndicator(boolean animate) {

        if (selectorContainer == null || selectorIndicator == null) {
            return;
        }

        selectorContainer.post(() -> {

            int halfWidth = selectorContainer.getWidth() / 2;

            if (halfWidth <= 0) return;

            FrameLayout.LayoutParams params =
                    (FrameLayout.LayoutParams)
                            selectorIndicator.getLayoutParams();

            params.width = halfWidth;
            selectorIndicator.setLayoutParams(params);

            float targetX = selectedPeriod.equals("daily")
                    ? 0f
                    : halfWidth;

            if (animate) {
                selectorIndicator.animate()
                        .translationX(targetX)
                        .setDuration(250)
                        .setInterpolator(
                                new android.view.animation.DecelerateInterpolator()
                        )
                        .start();
            } else {
                selectorIndicator.setTranslationX(targetX);
            }
        });
    }

    private void updateDateLabels() {

        Calendar today = Calendar.getInstance();

        SimpleDateFormat dateFormat =
                new SimpleDateFormat(
                        "EEEE, MMMM d, yyyy",
                        Locale.getDefault()
                );

        SimpleDateFormat shortDateFormat =
                new SimpleDateFormat(
                        "MMM d",
                        Locale.getDefault()
                );

        if (selectedPeriod.equals("daily")) {

            txtPeriodDescription.setText(
                    "Your exposure throughout today"
            );

            txtSelectedDates.setText(
                    dateFormat.format(today.getTime())
            );

        } else {

            Calendar startDate = (Calendar) today.clone();
            startDate.add(Calendar.DAY_OF_YEAR, -6);

            txtPeriodDescription.setText(
                    "Your daily averages and exposure over 7 days"
            );

            txtSelectedDates.setText(
                    shortDateFormat.format(startDate.getTime())
                            + " – "
                            + shortDateFormat.format(today.getTime())
                            + ", "
                            + today.get(Calendar.YEAR)
            );
        }
    }

    // ---------------------------------------------------------
    // LOAD DATABASE READINGS
    // ---------------------------------------------------------

    private void loadAnalytics() {

        resetAnalyticsValues();
        showLoadingCharts();

        if (authToken == null || authToken.trim().isEmpty()) {

            Log.e(TAG, "No authentication token found.");

            txtAverageHeat.setText("Login required");
            showEmptyCharts("Please log in to view analytics");
            return;
        }

        Log.d(TAG, "Requesting historical readings...");

        apiClient.getReadings(
                authToken,
                new ApiClient.ApiCallback() {

                    @Override
                    public void onSuccess(String response) {

                        if (!isAdded()) return;

                        requireActivity().runOnUiThread(() -> {

                            if (!isAdded()) return;

                            try {

                                JSONObject object = new JSONObject(response);

                                if (!object.optBoolean("success", false)) {
                                    throw new Exception(
                                            object.optString(
                                                    "message",
                                                    "Could not retrieve readings."
                                            )
                                    );
                                }

                                JSONArray readings =
                                        object.optJSONArray("readings");

                                if (readings == null) {
                                    throw new Exception(
                                            "The API did not return a readings array."
                                    );
                                }

                                allReadings.clear();

                                for (int i = 0; i < readings.length(); i++) {

                                    JSONObject item = readings.optJSONObject(i);

                                    if (item == null) continue;

                                    Reading reading = parseReading(item);

                                    if (reading != null) {
                                        allReadings.add(reading);
                                    }
                                }

                                Collections.sort(
                                        allReadings,
                                        Comparator.comparingLong(
                                                reading -> reading.timestamp
                                        )
                                );

                                Log.d(
                                        TAG,
                                        "Historical readings received: "
                                                + allReadings.size()
                                );

                                displaySelectedPeriod();

                            } catch (Exception e) {

                                Log.e(TAG, "Analytics parsing error", e);

                                resetAnalyticsValues();
                                showEmptyCharts(
                                        "Could not read analytics data"
                                );
                            }
                        });
                    }

                    @Override
                    public void onError(String error) {

                        if (!isAdded()) return;

                        requireActivity().runOnUiThread(() -> {

                            if (!isAdded()) return;

                            Log.e(TAG, "API error: " + error);

                            resetAnalyticsValues();

                            showEmptyCharts(
                                    "Unable to load historical readings"
                            );

                            txtAverageHeat.setText("Unavailable");
                        });
                    }
                }
        );
    }

    private Reading parseReading(JSONObject item) {

        try {

            Reading reading = new Reading();

            reading.timestamp = parseTimestamp(
                    item.optString("recorded_at", "")
            );

            if (reading.timestamp <= 0) return null;

            reading.heatIndex = item.optDouble("heat_index", -1);
            reading.uvIndex = item.optDouble("uv_index", -1);
            reading.uvDose = item.optDouble("uv_dose", -1);
            reading.heartRate = item.optDouble("heart_rate", 0);
            reading.strain = item.optDouble("strain_score", -1);

            reading.heatLevel = item.optInt("heat_level", 0);
            reading.uvLevel = item.optInt("uv_level", 0);

            return reading;

        } catch (Exception e) {

            Log.e(TAG, "Invalid reading", e);
            return null;
        }
    }

    private long parseTimestamp(String value) {

        String[] formats = {
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
        };

        for (String format : formats) {

            try {

                SimpleDateFormat parser =
                        new SimpleDateFormat(format, Locale.US);

                parser.setLenient(false);

                Date date = parser.parse(value);

                if (date != null) {
                    return date.getTime();
                }

            } catch (ParseException ignored) {
            }
        }

        Log.w(TAG, "Could not parse timestamp: " + value);

        return -1;
    }

    // ---------------------------------------------------------
    // FILTER READINGS
    // ---------------------------------------------------------

    private void displaySelectedPeriod() {

        if (!isAdded()) return;

        List<Reading> selected = getSelectedReadings();

        if (selected.isEmpty()) {

            resetAnalyticsValues();
            showEmptyCharts("No readings for this period");
            return;
        }

        calculateAnalytics(selected);
        updateCharts(selected);
    }

    private List<Reading> getSelectedReadings() {

        List<Reading> selected = new ArrayList<>();

        Calendar start = Calendar.getInstance();

        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);

        if (selectedPeriod.equals("weekly")) {
            start.add(Calendar.DAY_OF_YEAR, -6);
        }

        long startTime = start.getTimeInMillis();
        long endTime = System.currentTimeMillis();

        for (Reading reading : allReadings) {

            if (reading.timestamp >= startTime
                    && reading.timestamp <= endTime) {

                selected.add(reading);
            }
        }

        return selected;
    }

    // ---------------------------------------------------------
    // UV DOSE DAILY TOTALS
    // ---------------------------------------------------------

    /*
     * UV Dose is cumulative during a day.
     *
     * Therefore, readings from the same day must NOT be added
     * together. The last recorded value for each day represents
     * that day's cumulative UV Dose.
     *
     * The readings are sorted from oldest to newest before this
     * method is called. TreeMap keeps the dates in chronological
     * order and each later reading replaces the earlier value.
     */
    private Map<Long, Double> getDailyFinalUVDoses(
            List<Reading> readings
    ) {

        Map<Long, Double> dailyDoses = new TreeMap<>();

        for (Reading reading : readings) {

            if (reading.uvDose < 0) continue;

            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(reading.timestamp);

            calendar.set(Calendar.HOUR_OF_DAY, 0);
            calendar.set(Calendar.MINUTE, 0);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);

            long dayKey = calendar.getTimeInMillis();

            // Overwrite with the latest cumulative value for this day.
            dailyDoses.put(dayKey, reading.uvDose);
        }

        return dailyDoses;
    }

    // ---------------------------------------------------------
    // ANALYTICS CALCULATIONS
    // ---------------------------------------------------------

    private void calculateAnalytics(List<Reading> readings) {

        double heatTotal = 0;
        int heatCount = 0;

        double highestUV = 0;

        double heartTotal = 0;
        double highestHeart = 0;
        int heartCount = 0;

        double strainTotal = 0;
        int strainCount = 0;

        long normalMillis = 0;
        long cautionMillis = 0;
        long warningMillis = 0;
        long dangerMillis = 0;

        long trackedMillis = 0;

        final long MAX_SAMPLE_INTERVAL = 5 * 60 * 1000L;

        for (int i = 0; i < readings.size(); i++) {

            Reading reading = readings.get(i);

            if (reading.heatIndex >= 0) {
                heatTotal += reading.heatIndex;
                heatCount++;
            }

            if (reading.uvIndex >= 0) {
                highestUV = Math.max(highestUV, reading.uvIndex);
            }

            if (reading.heartRate > 0) {

                heartTotal += reading.heartRate;
                highestHeart = Math.max(highestHeart, reading.heartRate);
                heartCount++;
            }

            if (reading.strain >= 0) {
                strainTotal += reading.strain;
                strainCount++;
            }

            long interval = 0;

            if (i < readings.size() - 1) {

                interval = readings.get(i + 1).timestamp
                        - reading.timestamp;

                if (interval < 0 || interval > MAX_SAMPLE_INTERVAL) {
                    interval = 0;
                }
            }

            trackedMillis += interval;

            int riskLevel = Math.max(
                    reading.heatLevel,
                    reading.uvLevel
            );

            if (riskLevel <= 1) {
                normalMillis += interval;
            } else if (riskLevel == 2) {
                cautionMillis += interval;
            } else if (riskLevel == 3) {
                warningMillis += interval;
            } else {
                dangerMillis += interval;
            }
        }

        if (heatCount > 0) {

            txtAverageHeat.setText(
                    String.format(
                            Locale.getDefault(),
                            "%.1f °C",
                            heatTotal / heatCount
                    )
            );
        }

        txtHighestUV.setText(
                String.format(Locale.getDefault(), "%.1f", highestUV)
        );

        // Correct daily/weekly UV Dose calculation.
        Map<Long, Double> dailyDoses =
                getDailyFinalUVDoses(readings);

        double totalUVDose = 0;

        for (Double dailyDose : dailyDoses.values()) {
            totalUVDose += dailyDose;
        }

        updateUVDoseLabel();

        if (dailyDoses.isEmpty()) {

            txtTotalUVDose.setText("-- J/m²");

        } else {

            txtTotalUVDose.setText(
                    String.format(
                            Locale.getDefault(),
                            "%.1f J/m²",
                            totalUVDose
                    )
            );
        }

        txtOutdoorDuration.setText(formatDuration(trackedMillis));
        txtTotalMonitoredTime.setText(formatDuration(trackedMillis));

        txtNormalTime.setText(formatDuration(normalMillis));
        txtCautionTime.setText(formatDuration(cautionMillis));
        txtWarningTime.setText(formatDuration(warningMillis));
        txtDangerTime.setText(formatDuration(dangerMillis));

        updateRiskDistribution(
                trackedMillis,
                normalMillis,
                cautionMillis,
                warningMillis,
                dangerMillis
        );

        if (heartCount > 0) {

            txtAverageHeartRate.setText(
                    String.format(
                            Locale.getDefault(),
                            "%.0f BPM",
                            heartTotal / heartCount
                    )
            );

            txtHighestHeartRate.setText(
                    String.format(
                            Locale.getDefault(),
                            "%.0f BPM",
                            highestHeart
                    )
            );

        } else {

            txtAverageHeartRate.setText("N/A");
            txtHighestHeartRate.setText("N/A");
        }

        if (strainCount > 0) {

            txtAverageStrain.setText(
                    String.format(
                            Locale.getDefault(),
                            "%.1f",
                            strainTotal / strainCount
                    )
            );
        } else {
            txtAverageStrain.setText("N/A");
        }
    }

    private void updateRiskDistribution(
            long total,
            long normal,
            long caution,
            long warning,
            long danger
    ) {

        if (total <= 0) {

            txtNormalPercent.setText("0%");
            txtCautionPercent.setText("0%");
            txtWarningPercent.setText("0%");
            txtDangerPercent.setText("0%");

            progressNormal.setProgress(0);
            progressCaution.setProgress(0);
            progressWarning.setProgress(0);
            progressDanger.setProgress(0);

            return;
        }

        setRiskPercentage(normal, total, txtNormalPercent, progressNormal);
        setRiskPercentage(caution, total, txtCautionPercent, progressCaution);
        setRiskPercentage(warning, total, txtWarningPercent, progressWarning);
        setRiskPercentage(danger, total, txtDangerPercent, progressDanger);
    }

    private void setRiskPercentage(
            long duration,
            long total,
            TextView percentageView,
            ProgressBar progressBar
    ) {

        double percentage =
                total > 0 ? (duration * 100.0 / total) : 0;

        percentageView.setText(
                String.format(
                        Locale.getDefault(),
                        "%.1f%%",
                        percentage
                )
        );

        progressBar.setProgress((int) Math.round(percentage));
    }

    private String formatDuration(long millis) {

        long minutes = millis / 60000L;

        long hours = minutes / 60;
        long remainingMinutes = minutes % 60;

        if (hours > 0) {
            return hours + "h " + remainingMinutes + "m";
        }

        return minutes + "m";
    }

    // ---------------------------------------------------------
    // CREATE DAILY OR WEEKLY CHART DATA
    // ---------------------------------------------------------

    private void updateCharts(List<Reading> readings) {

        List<ChartPoint> heatValues = new ArrayList<>();
        List<ChartPoint> uvValues = new ArrayList<>();
        List<ChartPoint> uvDoseValues = new ArrayList<>();
        List<ChartPoint> heartValues = new ArrayList<>();
        List<ChartPoint> strainValues = new ArrayList<>();

        boolean weekly = selectedPeriod.equals("weekly");

        if (!weekly) {

            // DAILY CHARTS
            for (Reading reading : readings) {

                if (reading.heatIndex >= 0) {
                    heatValues.add(new ChartPoint(
                            reading.timestamp,
                            (float) reading.heatIndex
                    ));
                }

                if (reading.uvIndex >= 0) {
                    uvValues.add(new ChartPoint(
                            reading.timestamp,
                            (float) reading.uvIndex
                    ));
                }

                // Daily UV Dose chart shows cumulative dose readings
                // throughout the selected day.
                if (reading.uvDose >= 0) {
                    uvDoseValues.add(new ChartPoint(
                            reading.timestamp,
                            (float) reading.uvDose
                    ));
                }

                if (reading.heartRate > 0) {
                    heartValues.add(new ChartPoint(
                            reading.timestamp,
                            (float) reading.heartRate
                    ));
                }

                if (reading.strain >= 0) {
                    strainValues.add(new ChartPoint(
                            reading.timestamp,
                            (float) reading.strain
                    ));
                }
            }

        } else {

            // WEEKLY CHARTS
            Map<Integer, DailyAverage> dailyGroups = new TreeMap<>();

            for (Reading reading : readings) {

                Calendar calendar = Calendar.getInstance();
                calendar.setTimeInMillis(reading.timestamp);

                int year = calendar.get(Calendar.YEAR);
                int dayOfYear = calendar.get(Calendar.DAY_OF_YEAR);
                int key = year * 1000 + dayOfYear;

                DailyAverage daily = dailyGroups.get(key);

                if (daily == null) {

                    daily = new DailyAverage();

                    calendar.set(Calendar.HOUR_OF_DAY, 12);
                    calendar.set(Calendar.MINUTE, 0);
                    calendar.set(Calendar.SECOND, 0);
                    calendar.set(Calendar.MILLISECOND, 0);

                    daily.timestamp = calendar.getTimeInMillis();

                    dailyGroups.put(key, daily);
                }

                if (reading.heatIndex >= 0) {
                    daily.heatTotal += reading.heatIndex;
                    daily.heatCount++;
                }

                if (reading.uvIndex >= 0) {
                    daily.uvTotal += reading.uvIndex;
                    daily.uvCount++;
                }

                if (reading.heartRate > 0) {
                    daily.heartTotal += reading.heartRate;
                    daily.heartCount++;
                }

                if (reading.strain >= 0) {
                    daily.strainTotal += reading.strain;
                    daily.strainCount++;
                }

                // Readings are sorted oldest to newest.
                // Replacing this value means it ends up as the final
                // cumulative UV Dose reading recorded on this day.
                if (reading.uvDose >= 0) {
                    daily.finalUVDose = reading.uvDose;
                }
            }

            for (DailyAverage daily : dailyGroups.values()) {

                if (daily.heatCount > 0) {
                    heatValues.add(new ChartPoint(
                            daily.timestamp,
                            (float) (daily.heatTotal / daily.heatCount)
                    ));
                }

                if (daily.uvCount > 0) {
                    uvValues.add(new ChartPoint(
                            daily.timestamp,
                            (float) (daily.uvTotal / daily.uvCount)
                    ));
                }

                // One final cumulative UV Dose value per day.
                if (daily.finalUVDose >= 0) {
                    uvDoseValues.add(new ChartPoint(
                            daily.timestamp,
                            (float) daily.finalUVDose
                    ));
                }

                if (daily.heartCount > 0) {
                    heartValues.add(new ChartPoint(
                            daily.timestamp,
                            (float) (daily.heartTotal / daily.heartCount)
                    ));
                }

                if (daily.strainCount > 0) {
                    strainValues.add(new ChartPoint(
                            daily.timestamp,
                            (float) (daily.strainTotal / daily.strainCount)
                    ));
                }
            }
        }

        addDataChart(
                heatChartContainer,
                PINK,
                heatValues,
                weekly ? "Weekly Average Heat Index" : "Heat Index",
                "°C",
                weekly
        );

        addDataChart(
                uvChartContainer,
                PURPLE,
                uvValues,
                weekly ? "Weekly Average UV Index" : "UV Index",
                "",
                weekly
        );

        addDataChart(
                uvDoseChartContainer,
                UV_DOSE_COLOR,
                uvDoseValues,
                weekly ? "Daily UV Dose (7 Days)" : "Accumulated UV Dose Today",
                "J/m²",
                weekly
        );

        addDataChart(
                heartChartContainer,
                PINK,
                heartValues,
                weekly ? "Weekly Average Heart Rate" : "Heart Rate",
                "BPM",
                weekly
        );

        addDataChart(
                strainChartContainer,
                PURPLE,
                strainValues,
                weekly ? "Weekly Average Strain Score" : "Strain Score",
                "",
                weekly
        );
    }

    // ---------------------------------------------------------
    // CHART DISPLAY HELPERS
    // ---------------------------------------------------------

    private void showLoadingCharts() {

        addEmptyChart(heatChartContainer, PINK, "Loading heat readings...");
        addEmptyChart(uvChartContainer, PURPLE, "Loading UV readings...");
        addEmptyChart(uvDoseChartContainer, UV_DOSE_COLOR, "Loading UV Dose...");
        addEmptyChart(heartChartContainer, PINK, "Loading heart rate...");
        addEmptyChart(strainChartContainer, PURPLE, "Loading strain...");
    }

    private void showEmptyCharts(String message) {

        addEmptyChart(heatChartContainer, PINK, message);
        addEmptyChart(uvChartContainer, PURPLE, message);
        addEmptyChart(uvDoseChartContainer, UV_DOSE_COLOR, message);
        addEmptyChart(heartChartContainer, PINK, message);
        addEmptyChart(strainChartContainer, PURPLE, message);
    }

    private void addEmptyChart(
            FrameLayout container,
            int lineColor,
            String message
    ) {

        if (container == null) return;

        container.removeAllViews();

        TrendChartView chart = new TrendChartView(
                requireContext(),
                lineColor,
                message
        );

        container.addView(
                chart,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                )
        );
    }

    private void addDataChart(
            FrameLayout container,
            int lineColor,
            List<ChartPoint> values,
            String title,
            String unit,
            boolean weekly
    ) {

        if (container == null) return;

        container.removeAllViews();

        TrendChartView chart = new TrendChartView(
                requireContext(),
                lineColor,
                values,
                title,
                unit,
                weekly
        );

        container.addView(
                chart,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                )
        );
    }

    private void resetAnalyticsValues() {

        txtAverageHeat.setText("-- °C");
        txtHighestUV.setText("--");
        txtTotalUVDose.setText("-- J/m²");
        txtOutdoorDuration.setText("--");

        updateUVDoseLabel();

        txtTotalMonitoredTime.setText("--");

        txtNormalTime.setText("--");
        txtCautionTime.setText("--");
        txtWarningTime.setText("--");
        txtDangerTime.setText("--");

        txtNormalPercent.setText("--");
        txtCautionPercent.setText("--");
        txtWarningPercent.setText("--");
        txtDangerPercent.setText("--");

        progressNormal.setProgress(0);
        progressCaution.setProgress(0);
        progressWarning.setProgress(0);
        progressDanger.setProgress(0);

        txtAverageHeartRate.setText("-- BPM");
        txtHighestHeartRate.setText("-- BPM");
        txtAverageStrain.setText("--");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (apiClient != null) {
            apiClient.shutdown();
            apiClient = null;
        }
    }

    public String getSelectedPeriod() {
        return selectedPeriod;
    }

    // ---------------------------------------------------------
    // INTERACTIVE GRAPH VIEW
    // ---------------------------------------------------------

    private static class TrendChartView extends View {

        private final Paint paint =
                new Paint(Paint.ANTI_ALIAS_FLAG);

        private final int lineColor;
        private final String emptyMessage;
        private final String chartTitle;
        private final String unit;

        private final List<ChartPoint> points;
        private final boolean weekly;

        // -1 means no point is selected and no tooltip is visible.
        private int selectedIndex = -1;

        private float chartLeft;
        private float chartRight;
        private float chartTop;
        private float chartBottom;

        private float[] pointX;
        private float[] pointY;

        private final SimpleDateFormat dailyFormat =
                new SimpleDateFormat("hh:mm a", Locale.getDefault());

        private final SimpleDateFormat weeklyFormat =
                new SimpleDateFormat("EEE", Locale.getDefault());

        private final SimpleDateFormat selectedDailyFormat =
                new SimpleDateFormat(
                        "MMM d, yyyy • hh:mm a",
                        Locale.getDefault()
                );

        private final SimpleDateFormat selectedWeeklyFormat =
                new SimpleDateFormat(
                        "EEEE, MMM d",
                        Locale.getDefault()
                );

        public TrendChartView(
                android.content.Context context,
                int lineColor,
                String message
        ) {
            super(context);

            this.lineColor = lineColor;
            this.emptyMessage = message;
            this.chartTitle = "";
            this.unit = "";
            this.points = new ArrayList<>();
            this.weekly = false;

            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        public TrendChartView(
                android.content.Context context,
                int lineColor,
                List<ChartPoint> points,
                String title,
                String unit,
                boolean weekly
        ) {
            super(context);

            this.lineColor = lineColor;
            this.points = new ArrayList<>(points);
            this.chartTitle = title;
            this.unit = unit;
            this.weekly = weekly;
            this.emptyMessage = null;

            selectedIndex = -1;

            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        private float dp(float value) {
            return value * getResources()
                    .getDisplayMetrics().density;
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {

            super.onDraw(canvas);

            float width = getWidth();
            float height = getHeight();

            if (width <= 0 || height <= 0) return;

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(WHITE);
            paint.setTextSize(dp(12));
            paint.setFakeBoldText(true);
            paint.setTextAlign(Paint.Align.LEFT);

            if (chartTitle != null && !chartTitle.isEmpty()) {
                canvas.drawText(
                        chartTitle,
                        dp(4),
                        dp(15),
                        paint
                );
            }

            if (points.isEmpty()) {

                paint.setFakeBoldText(false);
                paint.setColor(MUTED);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(dp(12));

                canvas.drawText(
                        emptyMessage == null ? "No data" : emptyMessage,
                        width / 2f,
                        height / 2f,
                        paint
                );

                return;
            }

            chartLeft = dp(47);
            chartRight = width - dp(12);
            chartTop = dp(54);
            chartBottom = height - dp(32);

            if (chartRight <= chartLeft || chartBottom <= chartTop) {
                return;
            }

            drawGrid(canvas);
            drawGraph(canvas);
            drawTimeLabels(canvas);
            drawSelectedReading(canvas);
        }

        // -----------------------------------------------------
        // Y AXIS AND GRID
        // -----------------------------------------------------

        private void drawGrid(Canvas canvas) {

            float min = getRangeMinimum();
            float max = getRangeMaximum();

            paint.setStrokeWidth(dp(1));
            paint.setColor(BORDER);
            paint.setStyle(Paint.Style.STROKE);

            paint.setTextSize(dp(9));
            paint.setTextAlign(Paint.Align.RIGHT);

            for (int i = 0; i <= 4; i++) {

                float fraction = i / 4f;

                float y = chartTop
                        + fraction * (chartBottom - chartTop);

                canvas.drawLine(
                        chartLeft,
                        y,
                        chartRight,
                        y,
                        paint
                );

                float value = max - fraction * (max - min);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(MUTED);

                String label = String.format(
                        Locale.getDefault(),
                        "%.1f",
                        value
                );

                canvas.drawText(
                        label,
                        chartLeft - dp(6),
                        y + dp(3),
                        paint
                );

                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(BORDER);
            }
        }

        private float getMinimum() {

            float min = Float.MAX_VALUE;

            for (ChartPoint point : points) {
                min = Math.min(min, point.value);
            }

            return min;
        }

        private float getMaximum() {

            float max = -Float.MAX_VALUE;

            for (ChartPoint point : points) {
                max = Math.max(max, point.value);
            }

            return max;
        }

        private float getRangeMinimum() {

            float min = getMinimum();
            float max = getMaximum();

            if (min == max) {
                return min - 1f;
            }

            return min - (max - min) * 0.15f;
        }

        private float getRangeMaximum() {

            float min = getMinimum();
            float max = getMaximum();

            if (min == max) {
                return max + 1f;
            }

            return max + (max - min) * 0.15f;
        }

        // -----------------------------------------------------
        // LINE AND POINTS
        // -----------------------------------------------------

        private void drawGraph(Canvas canvas) {

            float min = getRangeMinimum();
            float max = getRangeMaximum();

            int count = points.size();

            pointX = new float[count];
            pointY = new float[count];

            Path path = new Path();

            for (int i = 0; i < count; i++) {

                ChartPoint point = points.get(i);

                float x;

                if (count == 1) {
                    x = (chartLeft + chartRight) / 2f;
                } else {
                    x = chartLeft
                            + (chartRight - chartLeft)
                            * i / (count - 1f);
                }

                float normalized =
                        (point.value - min) / (max - min);

                float y = chartBottom
                        - normalized * (chartBottom - chartTop);

                pointX[i] = x;
                pointY[i] = y;

                if (i == 0) {
                    path.moveTo(x, y);
                } else {
                    path.lineTo(x, y);
                }
            }

            paint.setColor(lineColor);
            paint.setStrokeWidth(dp(2.5f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);

            canvas.drawPath(path, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(lineColor);

            for (int i = 0; i < count; i++) {

                canvas.drawCircle(
                        pointX[i],
                        pointY[i],
                        dp(3),
                        paint
                );
            }
        }

        // -----------------------------------------------------
        // X AXIS LABELS
        // -----------------------------------------------------

        private void drawTimeLabels(Canvas canvas) {

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(MUTED);
            paint.setTextSize(dp(9));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setFakeBoldText(false);

            int count = points.size();

            if (weekly) {

                paint.setTextSize(dp(8));

                for (int i = 0; i < count; i++) {

                    String label = weeklyFormat.format(
                            new Date(points.get(i).timestamp)
                    );

                    canvas.drawText(
                            label,
                            pointX[i],
                            getHeight() - dp(8),
                            paint
                    );
                }

            } else {

                int[] indexes = {
                        0,
                        count / 2,
                        count - 1
                };

                for (int index : indexes) {

                    if (index < 0 || index >= count) continue;

                    String label = dailyFormat.format(
                            new Date(points.get(index).timestamp)
                    );

                    canvas.drawText(
                            label,
                            pointX[index],
                            getHeight() - dp(8),
                            paint
                    );
                }
            }
        }

        // -----------------------------------------------------
        // SELECTED POINT AND VALUE
        // -----------------------------------------------------

        private void drawSelectedReading(Canvas canvas) {

            if (selectedIndex < 0
                    || selectedIndex >= points.size()
                    || pointX == null
                    || pointY == null) {
                return;
            }

            ChartPoint selected = points.get(selectedIndex);

            float x = pointX[selectedIndex];
            float y = pointY[selectedIndex];

            paint.setColor(lineColor);
            paint.setStrokeWidth(dp(1));
            paint.setAlpha(150);
            paint.setStyle(Paint.Style.STROKE);

            canvas.drawLine(
                    x,
                    chartTop,
                    x,
                    chartBottom,
                    paint
            );

            paint.setAlpha(255);
            paint.setColor(lineColor);
            paint.setStyle(Paint.Style.FILL);

            canvas.drawCircle(
                    x,
                    y,
                    dp(7),
                    paint
            );

            paint.setColor(Color.WHITE);

            canvas.drawCircle(
                    x,
                    y,
                    dp(3),
                    paint
            );

            String valueText = String.format(
                    Locale.getDefault(),
                    "%.1f %s",
                    selected.value,
                    unit
            ).trim();

            String timeText = weekly
                    ? selectedWeeklyFormat.format(
                    new Date(selected.timestamp)
            )
                    : selectedDailyFormat.format(
                    new Date(selected.timestamp)
            );

            float boxWidth = dp(160);
            float boxHeight = dp(42);
            float edgePadding = dp(4);
            float gap = dp(10);

            float boxLeft = x - boxWidth / 2f;

            boxLeft = Math.max(
                    edgePadding,
                    Math.min(
                            boxLeft,
                            getWidth() - boxWidth - edgePadding
                    )
            );

            float boxTop = y - boxHeight - gap;

            if (boxTop < dp(20)) {
                boxTop = y + gap;
            }

            if (boxTop + boxHeight > getHeight() - dp(4)) {
                boxTop = getHeight() - boxHeight - dp(4);
            }

            paint.setColor(Color.rgb(47, 47, 56));
            paint.setStyle(Paint.Style.FILL);

            canvas.drawRoundRect(
                    boxLeft,
                    boxTop,
                    boxLeft + boxWidth,
                    boxTop + boxHeight,
                    dp(7),
                    dp(7),
                    paint
            );

            paint.setColor(lineColor);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(dp(12));
            paint.setFakeBoldText(true);

            canvas.drawText(
                    valueText,
                    boxLeft + dp(8),
                    boxTop + dp(16),
                    paint
            );

            paint.setColor(Color.rgb(210, 210, 215));
            paint.setTextSize(dp(9));
            paint.setFakeBoldText(false);

            canvas.drawText(
                    timeText,
                    boxLeft + dp(8),
                    boxTop + dp(32),
                    paint
            );
        }

        // -----------------------------------------------------
        // TOUCH INTERACTION
        // -----------------------------------------------------

        @Override
        public boolean onTouchEvent(MotionEvent event) {

            if (points.isEmpty() || pointX == null || pointY == null) {
                return false;
            }

            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                return true;
            }

            if (event.getAction() == MotionEvent.ACTION_UP) {

                float touchX = event.getX();
                float touchY = event.getY();

                int nearestIndex = -1;
                float nearestDistance = Float.MAX_VALUE;

                for (int i = 0; i < points.size(); i++) {

                    float dx = touchX - pointX[i];
                    float dy = touchY - pointY[i];

                    float distance = (float) Math.sqrt(
                            dx * dx + dy * dy
                    );

                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearestIndex = i;
                    }
                }

                if (nearestIndex >= 0
                        && nearestDistance <= dp(40)) {

                    if (selectedIndex == nearestIndex) {
                        selectedIndex = -1;
                    } else {
                        selectedIndex = nearestIndex;
                    }

                } else {

                    selectedIndex = -1;
                }

                invalidate();
                performClick();

                return true;
            }

            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}