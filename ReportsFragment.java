package com.example.sunsense;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.sunsense.network.ApiClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public class ReportsFragment extends Fragment {

    private static final int COLOR_BACKGROUND = 0xFF17191D;
    private static final int COLOR_SURFACE = 0xFF242830;
    private static final int COLOR_SURFACE_DARK = 0xFF1D2128;
    private static final int COLOR_SURFACE_LIGHT = 0xFF2B303A;
    private static final int COLOR_PURPLE = 0xFFB9A8E8;
    private static final int COLOR_PURPLE_DARK = 0xFF8878B8;
    private static final int COLOR_TEXT = 0xFFF0EFF4;
    private static final int COLOR_MUTED = 0xFFAAAAB5;
    private static final int COLOR_BORDER = 0xFF383D48;
    private static final int COLOR_GREEN = 0xFF91C9A2;
    private static final int COLOR_ORANGE = 0xFFE5B77F;
    private static final int COLOR_RED = 0xFFE39A9A;
    private static final int COLOR_BLUE = 0xFF9CBBD7;

    private Button dailyButton;
    private Button weeklyButton;
    private Button monthlyButton;
    private Button generateButton;
    private Button exportButton;

    private TextView statusText;
    private TextView reportPeriodText;
    private ProgressBar progressBar;

    private LinearLayout reportCardsContainer;

    private ApiClient apiClient;
    private String authToken;

    private final ArrayList<JSONObject> allReadings = new ArrayList<>();
    private final ArrayList<JSONObject> filteredReadings = new ArrayList<>();

    private String selectedPeriod = null;
    private String generatedPeriod = null;
    private int expandedReport = -1;

    private String pendingPdfContent = "";

    private ActivityResultLauncher<Intent> pdfLauncher;

    private final String[] reportTitles = {
            "Environmental Exposure",
            "Physical Activity",
            "Period Summary",
            "Preventive Recommendations"
    };

    private final String[] reportSubtitles = {
            "Heat, UV and environmental conditions",
            "Heart rate and activity patterns",
            "An overview of your selected period",
            "Personal safety reminders from your readings"
    };

    private final String[] reportIcons = {"☀", "♥", "▤", "✓"};

    public ReportsFragment() {
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        apiClient = new ApiClient();

        if (getContext() != null) {
            authToken = requireContext()
                    .getSharedPreferences("SunSenseSession", Activity.MODE_PRIVATE)
                    .getString("auth_token", "");
        }

        pdfLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK
                            && result.getData() != null
                            && result.getData().getData() != null) {
                        savePdf(result.getData().getData());
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull android.view.LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_reports, container, false);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        dailyButton = view.findViewById(R.id.dailyButton);
        weeklyButton = view.findViewById(R.id.weeklyButton);
        monthlyButton = view.findViewById(R.id.monthlyButton);
        generateButton = view.findViewById(R.id.generateButton);
        exportButton = view.findViewById(R.id.exportButton);

        statusText = view.findViewById(R.id.reportStatusText);
        reportPeriodText = view.findViewById(R.id.reportPeriodText);
        progressBar = view.findViewById(R.id.reportProgressBar);
        reportCardsContainer = view.findViewById(R.id.reportCardsContainer);

        // Every time the Reports tab is opened, start with no period selected.
        selectedPeriod = null;
        generatedPeriod = null;
        expandedReport = -1;

        updatePeriodButtons();
        generateButton.setEnabled(false);
        generateButton.setAlpha(0.45f);

        exportButton.setEnabled(false);
        exportButton.setAlpha(0.4f);
        exportButton.setBackgroundTintList(null);
        exportButton.setTextColor(
                getResources().getColorStateList(R.color.report_export_text)
        );

        reportPeriodText.setVisibility(View.GONE);

        createReportCards(false);

        dailyButton.setOnClickListener(v -> selectPeriod("Daily"));
        weeklyButton.setOnClickListener(v -> selectPeriod("Weekly"));
        monthlyButton.setOnClickListener(v -> selectPeriod("Monthly"));

        generateButton.setOnClickListener(v -> generateReport());
        exportButton.setOnClickListener(v -> exportPdf());

        loadReadings();
    }

    // ---------------------------------------------------------
    // PERIOD SELECTOR
    // ---------------------------------------------------------

    private void selectPeriod(String period) {
        selectedPeriod = period;
        generatedPeriod = null;
        expandedReport = -1;

        updatePeriodButtons();

        reportPeriodText.setVisibility(View.VISIBLE);
        reportPeriodText.setText("Selected period: " + period);

        exportButton.setEnabled(false);
        exportButton.setAlpha(0.4f);

        createReportCards(false);

        statusText.setText(
                "Press Generate Report to prepare your " +
                        period.toLowerCase(Locale.getDefault()) + " report."
        );
    }

    private void updatePeriodButtons() {
        stylePeriodButton(dailyButton, "Daily".equals(selectedPeriod));
        stylePeriodButton(weeklyButton, "Weekly".equals(selectedPeriod));
        stylePeriodButton(monthlyButton, "Monthly".equals(selectedPeriod));

        boolean canGenerate = selectedPeriod != null;

        generateButton.setEnabled(canGenerate);
        generateButton.setAlpha(canGenerate ? 1f : 0.45f);
    }

    private void stylePeriodButton(Button button, boolean selected) {
        if (button == null) return;

        // Let the XML selector handle the dark/violet background.
        button.setSelected(selected);
        button.setBackgroundResource(R.drawable.bg_report_period_button);
        button.setBackgroundTintList(null);

        // Selected = black text; unselected = light gray text.
        button.setTextColor(
                selected ? COLOR_BACKGROUND : 0xFFD0D0D8
        );

        button.setTypeface(
                null,
                selected ? Typeface.BOLD : Typeface.NORMAL
        );

        button.refreshDrawableState();
    }

    // ---------------------------------------------------------
    // API
    // ---------------------------------------------------------

    private void loadReadings() {
        if (authToken == null || authToken.trim().isEmpty()) {
            showStatus("Please log in again to load your monitoring data.");
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        statusText.setText("Loading your monitoring data...");

        apiClient.getReadings(authToken, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(String response) {
                if (!isAdded()) return;

                requireActivity().runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);

                    try {
                        JSONObject root = new JSONObject(response);

                        if (!root.optBoolean("success", false)) {
                            showStatus(root.optString(
                                    "message",
                                    "Unable to load monitoring data."
                            ));
                            return;
                        }

                        JSONArray readings = root.optJSONArray("readings");
                        allReadings.clear();

                        if (readings != null) {
                            for (int i = 0; i < readings.length(); i++) {
                                JSONObject reading = readings.optJSONObject(i);

                                if (reading != null) {
                                    allReadings.add(reading);
                                }
                            }
                        }

                        sortReadings();

                        if (allReadings.isEmpty()) {
                            showStatus(
                                    "No monitoring readings are available yet. " +
                                            "Connect your SunSense device and collect readings first."
                            );
                        } else {
                            showStatus(
                                    "Your monitoring data is ready. Select a period to generate a report."
                            );
                        }

                    } catch (JSONException e) {
                        showStatus("The server returned an unreadable response.");
                    }
                });
            }

            @Override
            public void onError(String error) {
                if (!isAdded()) return;

                requireActivity().runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    showStatus("Could not load reports: " + error);
                });
            }
        });
    }

    private void sortReadings() {
        Collections.sort(allReadings, (first, second) -> {
            Date date1 = parseDate(first.optString("recorded_at", ""));
            Date date2 = parseDate(second.optString("recorded_at", ""));

            if (date1 == null && date2 == null) return 0;
            if (date1 == null) return -1;
            if (date2 == null) return 1;

            return date1.compareTo(date2);
        });
    }

    // ---------------------------------------------------------
    // GENERATE REPORT
    // ---------------------------------------------------------

    private void generateReport() {
        if (selectedPeriod == null) {
            showStatus("Select Daily, Weekly, or Monthly first.");
            return;
        }

        if (allReadings.isEmpty()) {
            showStatus("There are no monitoring readings available.");
            return;
        }

        Calendar now = Calendar.getInstance();
        Calendar start = (Calendar) now.clone();

        if ("Daily".equals(selectedPeriod)) {
            start.set(Calendar.HOUR_OF_DAY, 0);
            start.set(Calendar.MINUTE, 0);
            start.set(Calendar.SECOND, 0);
            start.set(Calendar.MILLISECOND, 0);

        } else if ("Weekly".equals(selectedPeriod)) {
            start.add(Calendar.DAY_OF_YEAR, -6);
            start.set(Calendar.HOUR_OF_DAY, 0);
            start.set(Calendar.MINUTE, 0);
            start.set(Calendar.SECOND, 0);
            start.set(Calendar.MILLISECOND, 0);

        } else {
            start.set(Calendar.DAY_OF_MONTH, 1);
            start.set(Calendar.HOUR_OF_DAY, 0);
            start.set(Calendar.MINUTE, 0);
            start.set(Calendar.SECOND, 0);
            start.set(Calendar.MILLISECOND, 0);
        }

        Date startDate = start.getTime();
        Date endDate = now.getTime();

        filteredReadings.clear();

        for (JSONObject reading : allReadings) {
            Date date = parseDate(reading.optString("recorded_at", ""));

            if (date != null
                    && !date.before(startDate)
                    && !date.after(endDate)) {
                filteredReadings.add(reading);
            }
        }

        if (filteredReadings.isEmpty()) {
            generatedPeriod = null;
            createReportCards(false);

            exportButton.setEnabled(false);
            exportButton.setAlpha(0.4f);

            showStatus(
                    "No readings were recorded during this " +
                            selectedPeriod.toLowerCase(Locale.getDefault()) + " period."
            );
            return;
        }

        generatedPeriod = selectedPeriod;
        expandedReport = -1;

        reportPeriodText.setVisibility(View.VISIBLE);
        reportPeriodText.setText(
                selectedPeriod + " report  •  " +
                        formatDate(startDate) + " – " + formatDate(endDate)
        );

        createReportCards(true);

        exportButton.setEnabled(true);
        exportButton.setAlpha(1f);

        showStatus(
                filteredReadings.size() +
                        " readings included. Open a report section to explore your results."
        );
    }

    // ---------------------------------------------------------
    // REPORT CARDS AND ANIMATIONS
    // ---------------------------------------------------------

    private void createReportCards(boolean available) {
        reportCardsContainer.removeAllViews();

        for (int i = 0; i < reportTitles.length; i++) {
            final int index = i;

            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(15), dp(16), dp(15));
            card.setBackground(rounded(
                    available ? COLOR_SURFACE : 0xFF20232A,
                    19,
                    available ? COLOR_BORDER : 0xFF2C3038,
                    1
            ));

            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            cardParams.bottomMargin = dp(12);
            card.setLayoutParams(cardParams);

            LinearLayout heading = new LinearLayout(requireContext());
            heading.setOrientation(LinearLayout.HORIZONTAL);
            heading.setGravity(Gravity.CENTER_VERTICAL);

            TextView icon = new TextView(requireContext());
            icon.setText(reportIcons[i]);
            icon.setTextSize(21);
            icon.setGravity(Gravity.CENTER);
            icon.setTextColor(available ? COLOR_PURPLE : 0xFF777B86);
            icon.setBackground(rounded(
                    available ? 0xFF30313D : 0xFF252830,
                    14,
                    0,
                    0
            ));

            heading.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

            LinearLayout titleGroup = new LinearLayout(requireContext());
            titleGroup.setOrientation(LinearLayout.VERTICAL);
            titleGroup.setPadding(dp(13), 0, dp(8), 0);

            TextView title = new TextView(requireContext());
            title.setText(reportTitles[i]);
            title.setTextColor(available ? COLOR_TEXT : 0xFF9295A0);
            title.setTextSize(14);
            title.setTypeface(null, Typeface.BOLD);

            TextView subtitle = new TextView(requireContext());
            subtitle.setText(reportSubtitles[i]);
            subtitle.setTextColor(available ? COLOR_MUTED : 0xFF777B85);
            subtitle.setTextSize(11);
            subtitle.setPadding(0, dp(4), 0, 0);

            titleGroup.addView(title);
            titleGroup.addView(subtitle);

            heading.addView(titleGroup, new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
            ));

            TextView arrow = new TextView(requireContext());
            arrow.setText(available ? "⌄" : "•");
            arrow.setTextSize(22);
            arrow.setGravity(Gravity.CENTER);
            arrow.setTextColor(available ? COLOR_PURPLE : 0xFF686D78);
            heading.addView(arrow);

            card.addView(heading);

            LinearLayout details = new LinearLayout(requireContext());
            details.setOrientation(LinearLayout.VERTICAL);
            details.setVisibility(View.GONE);
            details.setAlpha(0f);
            details.setPadding(0, dp(14), 0, 0);

            View divider = new View(requireContext());
            divider.setBackgroundColor(COLOR_BORDER);
            details.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(1)
            ));

            if (available) {
                details.addView(buildReportDetails(index));
            } else {
                TextView lockedMessage = new TextView(requireContext());
                lockedMessage.setText("Generate a report to view this section.");
                lockedMessage.setTextColor(COLOR_MUTED);
                lockedMessage.setTextSize(12);
                lockedMessage.setPadding(0, dp(12), 0, dp(4));
                details.addView(lockedMessage);
            }

            card.addView(details);

            if (available) {
                card.setOnClickListener(v -> toggleReport(
                        index,
                        details,
                        arrow
                ));
            } else {
                card.setClickable(false);
                card.setAlpha(0.78f);
            }

            reportCardsContainer.addView(card);

            if (available) {
                // Smoothly reveal each report card one after another.
                card.setAlpha(0f);
                card.setTranslationY(dp(14));

                card.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(i * 75L)
                        .setDuration(330)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }
        }
    }

    private void toggleReport(
            int index,
            LinearLayout selectedDetails,
            TextView selectedArrow
    ) {
        boolean shouldOpen = expandedReport != index;

        // Close all report details first.
        for (int i = 0; i < reportCardsContainer.getChildCount(); i++) {
            View cardView = reportCardsContainer.getChildAt(i);

            if (!(cardView instanceof LinearLayout)) continue;

            LinearLayout card = (LinearLayout) cardView;

            if (card.getChildCount() < 2) continue;

            View detailsView = card.getChildAt(1);
            View headerView = card.getChildAt(0);

            if (detailsView instanceof LinearLayout) {
                LinearLayout details = (LinearLayout) detailsView;

                if (details.getVisibility() == View.VISIBLE) {
                    details.animate()
                            .alpha(0f)
                            .translationY(-dp(5))
                            .setDuration(130)
                            .withEndAction(() -> {
                                details.setVisibility(View.GONE);
                                details.setTranslationY(0f);
                            })
                            .start();
                }
            }

            if (headerView instanceof LinearLayout) {
                LinearLayout header = (LinearLayout) headerView;

                View last = header.getChildAt(header.getChildCount() - 1);
                if (last instanceof TextView) {
                    ((TextView) last).setText("⌄");
                }
            }
        }

        if (shouldOpen) {
            expandedReport = index;

            selectedDetails.setVisibility(View.VISIBLE);
            selectedDetails.setAlpha(0f);
            selectedDetails.setTranslationY(dp(9));

            selectedDetails.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(230)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            selectedArrow.setText("⌃");

        } else {
            expandedReport = -1;
            selectedDetails.setVisibility(View.GONE);
            selectedArrow.setText("⌄");
        }
    }

    // ---------------------------------------------------------
    // DETAIL LAYOUTS
    // ---------------------------------------------------------

    private View buildReportDetails(int index) {
        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(13), 0, dp(3));

        switch (index) {
            case 0:
                buildEnvironmentalDetails(content);
                break;

            case 1:
                buildActivityDetails(content);
                break;

            case 2:
                buildPeriodSummaryDetails(content);
                break;

            case 3:
                buildRecommendationsDetails(content);
                break;
        }

        return content;
    }

    private void buildEnvironmentalDetails(LinearLayout parent) {
        addSectionLabel(parent, "ENVIRONMENTAL OVERVIEW");

        addMetricPair(
                parent,
                "Average heat index",
                number(average("heat_index")) + " °C",
                "Highest heat index",
                number(maximum("heat_index")) + " °C"
        );

        addMetricPair(
                parent,
                "Highest UV index",
                number(maximum("uv_index")),
                "Maximum recorded UV dose",
                number(maximum("uv_dose"))
        );

        addSectionLabel(parent, "RISK DISTRIBUTION");

        int normal = 0, caution = 0, warning = 0, danger = 0;

        for (JSONObject reading : filteredReadings) {
            int level = Math.max(
                    reading.optInt("heat_level", 0),
                    reading.optInt("uv_level", 0)
            );

            if (level <= 1) normal++;
            else if (level == 2) caution++;
            else if (level == 3) warning++;
            else danger++;
        }

        addMetricPair(
                parent,
                "Normal readings",
                String.valueOf(normal),
                "Caution readings",
                String.valueOf(caution)
        );

        addMetricPair(
                parent,
                "Warning readings",
                String.valueOf(warning),
                "Danger readings",
                String.valueOf(danger)
        );

        addInfoPanel(
                parent,
                "About UV dose",
                "The maximum UV dose shown is the highest recorded value in this period. " +
                        "It is not the sum of all readings.",
                COLOR_BLUE
        );
    }

    private void buildActivityDetails(LinearLayout parent) {
        addSectionLabel(parent, "HEART RATE & STRAIN");

        String averageHeart = countPositive("heart_rate") == 0
                ? "No data" : number(average("heart_rate")) + " BPM";

        String highestHeart = countPositive("heart_rate") == 0
                ? "No data" : number(maximum("heart_rate")) + " BPM";

        String strain = countPositive("strain_score") == 0
                ? "No data" : number(average("strain_score"));

        addMetricPair(
                parent,
                "Average heart rate",
                averageHeart,
                "Highest heart rate",
                highestHeart
        );

        addMetricPair(
                parent,
                "Average strain score",
                strain,
                "Heart rate readings",
                String.valueOf(countPositive("heart_rate"))
        );

        int walking = 0, running = 0, resting = 0, other = 0;

        for (JSONObject reading : filteredReadings) {
            String activity = reading.optString("activity_type", "Unknown")
                    .toLowerCase(Locale.getDefault());

            if (activity.contains("walk")) walking++;
            else if (activity.contains("run") || activity.contains("exercise")) running++;
            else if (activity.contains("rest") || activity.contains("idle")) resting++;
            else if (!activity.equals("unknown") && !activity.isEmpty()) other++;
        }

        addSectionLabel(parent, "ACTIVITY PATTERNS");

        addMetricPair(
                parent,
                "Walking readings",
                String.valueOf(walking),
                "Running / exercise",
                String.valueOf(running)
        );

        addMetricPair(
                parent,
                "Resting readings",
                String.valueOf(resting),
                "Other activity",
                String.valueOf(other)
        );

        addInfoPanel(
                parent,
                "Sensor note",
                "Heart rate and strain values depend on sensor contact and movement. " +
                        "Review unusual readings in the context of your activity.",
                COLOR_BLUE
        );
    }

    private void buildPeriodSummaryDetails(LinearLayout parent) {
        addSectionLabel(parent, generatedPeriod.toUpperCase(Locale.getDefault()) + " OVERVIEW");

        addMetricPair(
                parent,
                "Total readings",
                String.valueOf(filteredReadings.size()),
                "Reporting period",
                generatedPeriod
        );

        addMetricPair(
                parent,
                "Average heat index",
                number(average("heat_index")) + " °C",
                "Average UV index",
                number(average("uv_index"))
        );

        addMetricPair(
                parent,
                "Average humidity",
                number(average("humidity")) + " %",
                "Average heart rate",
                countPositive("heart_rate") == 0
                        ? "No data"
                        : number(average("heart_rate")) + " BPM"
        );

        addInfoPanel(
                parent,
                "About this summary",
                "This section summarizes your " + generatedPeriod.toLowerCase(Locale.getDefault()) +
                        " monitoring period. It uses readings returned by the SunSense server. " +
                        "Missing sensor values are excluded from averages.",
                COLOR_BLUE
        );
    }

    private void buildRecommendationsDetails(LinearLayout parent) {
        addSectionLabel(parent, "YOUR PREVENTIVE REMINDERS");

        double highestHeat = maximum("heat_index");
        double highestUv = maximum("uv_index");

        if (countPositive("heat_index") == 0) {
            addRecommendation(
                    parent,
                    "Heat information unavailable",
                    "No heat index readings were found for this period. Check the temperature " +
                            "and humidity sensors.",
                    COLOR_BLUE
            );
        } else if (highestHeat >= 42) {
            addRecommendation(
                    parent,
                    "High heat alert",
                    "Your recorded heat index reached 42 °C or higher. Avoid prolonged heat " +
                            "exposure, move to a cooler area, and take cooling breaks.",
                    COLOR_RED
            );
        } else if (highestHeat >= 33) {
            addRecommendation(
                    parent,
                    "Extreme heat caution",
                    "Your recorded heat index reached 33–41 °C. Take frequent breaks in shaded " +
                            "or cool areas and maintain hydration.",
                    COLOR_ORANGE
            );
        } else if (highestHeat >= 27) {
            addRecommendation(
                    parent,
                    "Heat caution",
                    "Your recorded heat index reached at least 27 °C. Monitor how you feel, " +
                            "drink water regularly, and avoid unnecessary exertion in the heat.",
                    COLOR_ORANGE
            );
        } else {
            addRecommendation(
                    parent,
                    "Heat conditions",
                    "Recorded heat index remained below 27 °C. Continue monitoring because " +
                            "temperature and humidity can change.",
                    COLOR_GREEN
            );
        }

        if (countPositive("uv_index") == 0) {
            addRecommendation(
                    parent,
                    "UV information unavailable",
                    "No UV readings were found for this period. Check the UV sensor and its positioning.",
                    COLOR_BLUE
            );
        } else if (highestUv >= 8) {
            addRecommendation(
                    parent,
                    "Very high UV exposure",
                    "Your recorded UV index reached 8 or above. Seek shade, wear protective " +
                            "clothing and sunglasses, and apply broad-spectrum sunscreen.",
                    COLOR_RED
            );
        } else if (highestUv >= 6) {
            addRecommendation(
                    parent,
                    "High UV exposure",
                    "Your recorded UV index reached 6–7. Reduce direct sun exposure and use " +
                            "sun protection.",
                    COLOR_ORANGE
            );
        } else if (highestUv >= 3) {
            addRecommendation(
                    parent,
                    "Moderate UV exposure",
                    "Your recorded UV index reached 3–5. Consider shade, protective clothing, " +
                            "and sunscreen during outdoor activity.",
                    COLOR_ORANGE
            );
        } else {
            addRecommendation(
                    parent,
                    "UV conditions",
                    "Recorded UV index remained below 3. Continue monitoring UV conditions, " +
                            "especially during extended outdoor activity.",
                    COLOR_GREEN
            );
        }

        addInfoPanel(
                parent,
                "Reminder",
                "These are general preventive reminders based on recorded readings, not a " +
                        "medical assessment. Follow local safety guidance and seek help if you feel unwell.",
                COLOR_BLUE
        );
    }

    // ---------------------------------------------------------
    // ROUNDED INFORMATION COMPONENTS
    // ---------------------------------------------------------

    private void addSectionLabel(LinearLayout parent, String label) {
        TextView text = new TextView(requireContext());
        text.setText(label);
        text.setTextColor(COLOR_PURPLE);
        text.setTextSize(10);
        text.setLetterSpacing(0.08f);
        text.setTypeface(null, Typeface.BOLD);
        text.setPadding(0, dp(5), 0, dp(10));

        parent.addView(text);
    }

    private void addMetricPair(
            LinearLayout parent,
            String label1,
            String value1,
            String label2,
            String value2
    ) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.bottomMargin = dp(9);
        row.setLayoutParams(rowParams);

        row.addView(
                createMetricBox(label1, value1),
                new LinearLayout.LayoutParams(0, dp(88), 1f)
        );

        View spacer = new View(requireContext());
        row.addView(spacer, new LinearLayout.LayoutParams(dp(9), 1));

        row.addView(
                createMetricBox(label2, value2),
                new LinearLayout.LayoutParams(0, dp(88), 1f)
        );

        parent.addView(row);
    }

    private View createMetricBox(String label, String value) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        box.setBackground(rounded(
                COLOR_SURFACE_LIGHT,
                14,
                0,
                0
        ));

        TextView labelView = new TextView(requireContext());
        labelView.setText(label);
        labelView.setTextColor(COLOR_MUTED);
        labelView.setTextSize(10);
        labelView.setMaxLines(2);

        TextView valueView = new TextView(requireContext());
        valueView.setText(value);
        valueView.setTextColor(COLOR_TEXT);
        valueView.setTextSize(17);
        valueView.setTypeface(null, Typeface.BOLD);
        valueView.setPadding(0, dp(5), 0, 0);
        valueView.setMaxLines(1);

        box.addView(labelView);
        box.addView(valueView);

        return box;
    }

    private void addInfoPanel(
            LinearLayout parent,
            String title,
            String message,
            int accentColor
    ) {
        LinearLayout panel = new LinearLayout(requireContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(13), dp(12), dp(13), dp(12));
        panel.setBackground(rounded(
                0xFF292D36,
                14,
                0xFF383E49,
                1
        ));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dp(5);
        params.bottomMargin = dp(9);
        panel.setLayoutParams(params);

        TextView titleView = new TextView(requireContext());
        titleView.setText(title);
        titleView.setTextColor(accentColor);
        titleView.setTextSize(12);
        titleView.setTypeface(null, Typeface.BOLD);

        TextView messageView = new TextView(requireContext());
        messageView.setText(message);
        messageView.setTextColor(COLOR_MUTED);
        messageView.setTextSize(11);
        messageView.setLineSpacing(dp(3), 1f);
        messageView.setPadding(0, dp(6), 0, 0);

        panel.addView(titleView);
        panel.addView(messageView);

        parent.addView(panel);
    }

    private void addRecommendation(
            LinearLayout parent,
            String title,
            String message,
            int accentColor
    ) {
        LinearLayout panel = new LinearLayout(requireContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(13), dp(12), dp(13), dp(12));
        panel.setBackground(rounded(
                0xFF292D34,
                14,
                0xFF3A3F49,
                1
        ));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = dp(10);
        panel.setLayoutParams(params);

        View accent = new View(requireContext());
        accent.setBackground(rounded(accentColor, 3, accentColor, 0));
        panel.addView(accent, new LinearLayout.LayoutParams(
                dp(30), dp(3)
        ));

        TextView titleView = new TextView(requireContext());
        titleView.setText(title);
        titleView.setTextColor(accentColor);
        titleView.setTextSize(13);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setPadding(0, dp(9), 0, dp(5));

        TextView messageView = new TextView(requireContext());
        messageView.setText(message);
        messageView.setTextColor(COLOR_TEXT);
        messageView.setTextSize(12);
        messageView.setLineSpacing(dp(4), 1f);

        panel.addView(titleView);
        panel.addView(messageView);

        parent.addView(panel);
    }

    // ---------------------------------------------------------
    // DATA HELPERS
    // ---------------------------------------------------------

    private double average(String key) {
        double total = 0;
        int count = 0;

        for (JSONObject reading : filteredReadings) {
            if (!reading.has(key) || reading.isNull(key)) continue;

            double value = reading.optDouble(key, Double.NaN);

            if (!Double.isNaN(value)
                    && !Double.isInfinite(value)
                    && value > 0) {
                total += value;
                count++;
            }
        }

        return count == 0 ? 0 : total / count;
    }

    private double maximum(String key) {
        double highest = 0;

        for (JSONObject reading : filteredReadings) {
            double value = reading.optDouble(key, 0);

            if (value > highest && !Double.isInfinite(value)) {
                highest = value;
            }
        }

        return highest;
    }

    private int countPositive(String key) {
        int count = 0;

        for (JSONObject reading : filteredReadings) {
            double value = reading.optDouble(key, 0);

            if (value > 0 && !Double.isInfinite(value)) {
                count++;
            }
        }

        return count;
    }

    private String number(double value) {
        return String.format(Locale.getDefault(), "%.1f", value);
    }

    @Nullable
    private Date parseDate(String value) {
        if (value == null || value.trim().isEmpty()) return null;

        String[] formats = {
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
        };

        for (String format : formats) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(
                        format,
                        Locale.getDefault()
                );
                sdf.setLenient(false);
                return sdf.parse(value);
            } catch (Exception ignored) {
            }
        }

        return null;
    }

    private String formatDate(Date date) {
        return new SimpleDateFormat(
                "MMM d, yyyy",
                Locale.getDefault()
        ).format(date);
    }

    private GradientDrawable rounded(
            int color,
            int radiusDp,
            int strokeColor,
            int strokeDp
    ) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));

        if (strokeDp > 0) {
            drawable.setStroke(dp(strokeDp), strokeColor);
        }

        return drawable;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void showStatus(String message) {
        if (statusText != null) {
            statusText.setText(message);
        }
    }

    // ---------------------------------------------------------
    // PDF EXPORT
    // ---------------------------------------------------------

    private String reportTextForPdf(int index) {
        StringBuilder out = new StringBuilder();

        switch (index) {
            case 0:
                out.append("Environmental Exposure\n\n");
                out.append("Average heat index: ").append(number(average("heat_index"))).append(" C\n");
                out.append("Highest heat index: ").append(number(maximum("heat_index"))).append(" C\n");
                out.append("Highest UV index: ").append(number(maximum("uv_index"))).append("\n");
                out.append("Maximum recorded UV dose: ").append(number(maximum("uv_dose"))).append("\n");
                break;

            case 1:
                out.append("Physical Activity\n\n");
                out.append("Average heart rate: ")
                        .append(countPositive("heart_rate") == 0
                                ? "No data" : number(average("heart_rate")) + " BPM")
                        .append("\n");
                out.append("Highest heart rate: ")
                        .append(countPositive("heart_rate") == 0
                                ? "No data" : number(maximum("heart_rate")) + " BPM")
                        .append("\n");
                out.append("Average strain score: ")
                        .append(countPositive("strain_score") == 0
                                ? "No data" : number(average("strain_score")))
                        .append("\n");
                break;

            case 2:
                out.append(generatedPeriod).append(" Period Summary\n\n");
                out.append("Total readings: ").append(filteredReadings.size()).append("\n");
                out.append("Average heat index: ").append(number(average("heat_index"))).append(" C\n");
                out.append("Average UV index: ").append(number(average("uv_index"))).append("\n");
                out.append("Average humidity: ").append(number(average("humidity"))).append(" %\n");
                out.append("Average heart rate: ")
                        .append(countPositive("heart_rate") == 0
                                ? "No data" : number(average("heart_rate")) + " BPM")
                        .append("\n");
                break;

            case 3:
                out.append("Preventive Recommendations\n\n");
                out.append("Highest heat index: ").append(number(maximum("heat_index"))).append(" C\n");
                out.append("Highest UV index: ").append(number(maximum("uv_index"))).append("\n\n");
                out.append("Follow appropriate heat and UV precautions based on your recorded readings.\n");
                out.append("These are general preventive reminders, not a medical assessment.\n");
                break;
        }

        return out.toString();
    }

    private void exportPdf() {
        if (filteredReadings.isEmpty() || generatedPeriod == null) {
            Toast.makeText(
                    requireContext(),
                    "Generate a report first.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        StringBuilder content = new StringBuilder();

        content.append("SUNSENSE MONITORING REPORT\n\n");
        content.append("Reporting period: ").append(generatedPeriod).append("\n");
        content.append("Generated: ")
                .append(new SimpleDateFormat(
                        "MMM d, yyyy • h:mm a",
                        Locale.getDefault()
                ).format(new Date()))
                .append("\n");
        content.append("Readings included: ").append(filteredReadings.size()).append("\n\n");

        for (int i = 0; i < reportTitles.length; i++) {
            content.append(reportTextForPdf(i)).append("\n");
            content.append("----------------------------------------\n\n");
        }

        pendingPdfContent = content.toString();

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(
                Intent.EXTRA_TITLE,
                "SunSense_" + generatedPeriod + "_Report.pdf"
        );

        pdfLauncher.launch(intent);
    }

    private void savePdf(Uri uri) {
        PdfDocument document = new PdfDocument();

        try {
            Paint textPaint = new Paint();
            textPaint.setColor(android.graphics.Color.BLACK);
            textPaint.setTextSize(11f);
            textPaint.setAntiAlias(true);

            Paint titlePaint = new Paint();
            titlePaint.setColor(android.graphics.Color.BLACK);
            titlePaint.setTextSize(17f);
            titlePaint.setTypeface(Typeface.create(
                    Typeface.DEFAULT,
                    Typeface.BOLD
            ));
            titlePaint.setAntiAlias(true);

            int pageNumber = 1;
            int y = 55;

            PdfDocument.PageInfo info =
                    new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();

            PdfDocument.Page page = document.startPage(info);
            Canvas canvas = page.getCanvas();

            canvas.drawText("SUNSENSE MONITORING REPORT", 40, y, titlePaint);
            y += 35;

            String[] lines = pendingPdfContent.split("\n");

            for (String line : lines) {
                if (y > 790) {
                    document.finishPage(page);
                    pageNumber++;

                    info = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
                    page = document.startPage(info);
                    canvas = page.getCanvas();
                    y = 55;
                }

                if (line.isEmpty()) {
                    y += 12;
                    continue;
                }

                int start = 0;

                while (start < line.length()) {
                    int end = Math.min(start + 85, line.length());

                    canvas.drawText(
                            line.substring(start, end),
                            40,
                            y,
                            textPaint
                    );

                    y += 17;
                    start = end;

                    if (y > 790 && start < line.length()) {
                        document.finishPage(page);
                        pageNumber++;

                        info = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
                        page = document.startPage(info);
                        canvas = page.getCanvas();
                        y = 55;
                    }
                }
            }

            document.finishPage(page);

            try (OutputStream output = requireContext()
                    .getContentResolver().openOutputStream(uri)) {

                if (output == null) {
                    throw new Exception("Unable to open the selected file.");
                }

                document.writeTo(output);
            }

            Toast.makeText(
                    requireContext(),
                    "PDF report saved successfully.",
                    Toast.LENGTH_LONG
            ).show();

        } catch (Exception e) {
            Toast.makeText(
                    requireContext(),
                    "Could not save PDF: " + e.getMessage(),
                    Toast.LENGTH_LONG
            ).show();

        } finally {
            document.close();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (apiClient != null) {
            apiClient.shutdown();
        }
    }
}