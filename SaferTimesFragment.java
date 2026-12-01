
package com.example.sunsense;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SaferTimesFragment extends Fragment {

    private static final String TAG = "SaferTimes";

    private TextView locationText;
    private TextView statusText;
    private TextView forecastDateText;

    private LinearLayout saferTimesContainer;
    private LinearLayout hourlyForecastContainer;

    private LocationManager locationManager;
    private LocationListener locationListener;

    private ActivityResultLauncher<String[]> locationPermissionLauncher;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private boolean requestInProgress = false;

    private static class HourForecast {
        String time;
        Date dateTime;
        double temperature;
        double humidity;
        double uv;
        double heatIndex;
        String risk;
        int riskColor;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        locationPermissionLauncher =
                registerForActivityResult(
                        new ActivityResultContracts.RequestMultiplePermissions(),
                        result -> {

                            boolean granted =
                                    Boolean.TRUE.equals(
                                            result.get(Manifest.permission.ACCESS_FINE_LOCATION)
                                    ) ||
                                            Boolean.TRUE.equals(
                                                    result.get(Manifest.permission.ACCESS_COARSE_LOCATION)
                                            );

                            if (granted) {
                                getCurrentLocation();
                            } else {
                                requestInProgress = false;
                                showError(
                                        "Location permission is required to retrieve your local forecast."
                                );
                            }
                        }
                );
    }

    @Override
    public View onCreateView(
            LayoutInflater inflater,
            ViewGroup container,
            Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_safer_times,
                container,
                false
        );
    }

    @Override
    public void onViewCreated(
            View view,
            Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        locationText = view.findViewById(R.id.locationText);
        statusText = view.findViewById(R.id.statusText);
        forecastDateText = view.findViewById(R.id.forecastDateText);

        saferTimesContainer =
                view.findViewById(R.id.saferTimesContainer);

        hourlyForecastContainer =
                view.findViewById(R.id.hourlyForecastContainer);

        locationManager = (LocationManager)
                requireContext().getSystemService(Context.LOCATION_SERVICE);

        view.findViewById(R.id.refreshButton)
                .setOnClickListener(v -> refreshForecast());

        refreshForecast();
    }

    // ---------------------------------------------------------
    // REFRESH FORECAST
    // ---------------------------------------------------------

    private void refreshForecast() {

        if (!isAdded() || requestInProgress) {
            return;
        }

        requestInProgress = true;

        statusText.setText("Checking location...");
        locationText.setText("Getting your location...");

        saferTimesContainer.removeAllViews();
        hourlyForecastContainer.removeAllViews();

        checkLocationPermission();
    }

    // ---------------------------------------------------------
    // LOCATION PERMISSION
    // ---------------------------------------------------------

    private void checkLocationPermission() {

        if (!isAdded()) return;

        boolean fine = ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;

        boolean coarse = ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;

        if (!fine && !coarse) {

            requestInProgress = false;

            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });

            return;
        }

        getCurrentLocation();
    }

    // ---------------------------------------------------------
    // GET CURRENT LOCATION
    // ---------------------------------------------------------

    private void getCurrentLocation() {

        if (!isAdded()) return;

        try {

            boolean fine = ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED;

            boolean coarse = ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED;

            if (!fine && !coarse) {
                requestInProgress = false;
                return;
            }

            Location bestLocation = null;

            String[] providers = {
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.GPS_PROVIDER
            };

            for (String provider : providers) {

                try {

                    if (!locationManager.isProviderEnabled(provider)) {
                        continue;
                    }

                    Location last =
                            locationManager.getLastKnownLocation(provider);

                    if (last != null) {

                        long age = System.currentTimeMillis()
                                - last.getTime();

                        if (age <= 2 * 60 * 60 * 1000L) {

                            if (bestLocation == null ||
                                    last.getAccuracy() < bestLocation.getAccuracy()) {

                                bestLocation = last;
                            }
                        }
                    }

                } catch (SecurityException ignored) {
                }
            }

            if (bestLocation != null) {

                fetchForecast(
                        bestLocation.getLatitude(),
                        bestLocation.getLongitude()
                );

                return;
            }

            requestFreshLocation();

        } catch (SecurityException e) {

            requestInProgress = false;

            showError(
                    "Unable to access your location. Please check app permissions."
            );
        }
    }

    // ---------------------------------------------------------
    // REQUEST FRESH LOCATION
    // ---------------------------------------------------------

    private void requestFreshLocation() {

        if (!isAdded()) return;

        statusText.setText(
                "Waiting for your phone's location..."
        );

        boolean fine = ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;

        String provider = LocationManager.NETWORK_PROVIDER;

        if (fine &&
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {

            provider = LocationManager.GPS_PROVIDER;
        }

        String selectedProvider = provider;

        locationListener = new LocationListener() {

            @Override
            public void onLocationChanged(Location location) {

                if (locationListener != null) {

                    try {
                        locationManager.removeUpdates(locationListener);
                    } catch (SecurityException ignored) {
                    }
                }

                locationListener = null;

                fetchForecast(
                        location.getLatitude(),
                        location.getLongitude()
                );
            }

            @Override
            public void onProviderEnabled(String provider) {
            }

            @Override
            public void onProviderDisabled(String provider) {
            }

            @Override
            public void onStatusChanged(
                    String provider,
                    int status,
                    Bundle extras
            ) {
            }
        };

        try {

            locationManager.requestSingleUpdate(
                    selectedProvider,
                    locationListener,
                    Looper.getMainLooper()
            );

            mainHandler.postDelayed(() -> {

                if (locationListener != null && isAdded()) {

                    try {
                        locationManager.removeUpdates(locationListener);
                    } catch (SecurityException ignored) {
                    }

                    locationListener = null;

                    requestInProgress = false;

                    showError(
                            "Could not get your location. Turn on your phone's location service and try again."
                    );
                }

            }, 20000);

        } catch (SecurityException e) {

            requestInProgress = false;

            showError("Location permission is unavailable.");
        }
    }

    // ---------------------------------------------------------
    // OPEN-METEO FORECAST
    // ---------------------------------------------------------

    private void fetchForecast(
            double latitude,
            double longitude
    ) {

        if (!isAdded()) return;

        locationText.setText(
                String.format(
                        Locale.getDefault(),
                        "Finding place name... (%.4f, %.4f)",
                        latitude,
                        longitude
                )
        );

        statusText.setText("Retrieving Open-Meteo forecast...");

        executor.execute(() -> {

            HttpURLConnection connection = null;

            try {

                // Resolve readable location name in the background.
                String placeName = resolveLocationName(
                        latitude,
                        longitude
                );

                String urlString =
                        "https://api.open-meteo.com/v1/forecast"
                                + "?latitude=" + latitude
                                + "&longitude=" + longitude
                                + "&hourly=temperature_2m,relative_humidity_2m,uv_index"
                                + "&timezone=auto"
                                + "&forecast_days=2";

                URL url = new URL(urlString);

                connection = (HttpURLConnection) url.openConnection();

                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);

                connection.setRequestProperty(
                        "Accept",
                        "application/json"
                );

                int responseCode = connection.getResponseCode();

                InputStream inputStream;

                if (responseCode >= 200 && responseCode < 300) {
                    inputStream = connection.getInputStream();
                } else {
                    inputStream = connection.getErrorStream();
                }

                if (inputStream == null) {
                    throw new Exception(
                            "No response received from Open-Meteo."
                    );
                }

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(inputStream)
                );

                StringBuilder response = new StringBuilder();

                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }

                reader.close();

                if (responseCode < 200 || responseCode >= 300) {
                    throw new Exception(
                            "Weather service returned HTTP " + responseCode
                    );
                }

                JSONObject json = new JSONObject(
                        response.toString()
                );

                List<HourForecast> forecasts =
                        parseForecast(json);

                if (forecasts.isEmpty()) {
                    throw new Exception(
                            "No hourly forecast data is available."
                    );
                }

                if (!isAdded()) return;

                mainHandler.post(() -> {

                    if (!isAdded()) return;

                    requestInProgress = false;

                    locationText.setText(placeName);

                    displayForecast(forecasts);

                    statusText.setText(
                            "Forecast updated successfully."
                    );
                });

            } catch (Exception e) {

                Log.e(
                        TAG,
                        "Forecast error",
                        e
                );

                if (isAdded()) {

                    mainHandler.post(() -> {

                        if (!isAdded()) return;

                        requestInProgress = false;

                        showError(
                                "Unable to retrieve the forecast. Check your internet connection and try again."
                        );
                    });
                }

            } finally {

                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    // ---------------------------------------------------------
    // REVERSE GEOCODING
    // COORDINATES TO READABLE LOCATION NAME
    // ---------------------------------------------------------

    private String resolveLocationName(
            double latitude,
            double longitude
    ) {

        String coordinateFallback = String.format(
                Locale.getDefault(),
                "Location: %.4f, %.4f",
                latitude,
                longitude
        );

        if (!Geocoder.isPresent()) {
            return coordinateFallback;
        }

        try {

            Geocoder geocoder = new Geocoder(
                    requireContext(),
                    Locale.getDefault()
            );

            // This blocking lookup runs on the background executor,
            // never on the main UI thread.
            List<Address> addresses = geocoder.getFromLocation(
                    latitude,
                    longitude,
                    1
            );

            if (addresses == null || addresses.isEmpty()) {
                return coordinateFallback;
            }

            Address address = addresses.get(0);

            LinkedHashSet<String> parts = new LinkedHashSet<>();

            addAddressPart(parts, address.getLocality());
            addAddressPart(parts, address.getSubAdminArea());
            addAddressPart(parts, address.getAdminArea());
            addAddressPart(parts, address.getCountryName());

            if (!parts.isEmpty()) {

                StringBuilder result = new StringBuilder();

                for (String part : parts) {

                    if (result.length() > 0) {
                        result.append(", ");
                    }

                    result.append(part);
                }

                return result.toString();
            }

        } catch (Exception e) {

            Log.w(
                    TAG,
                    "Could not resolve location name: " + e.getMessage()
            );
        }

        return coordinateFallback;
    }

    private void addAddressPart(
            LinkedHashSet<String> parts,
            String value
    ) {

        if (value == null || value.trim().isEmpty()) {
            return;
        }

        parts.add(value.trim());
    }

    // ---------------------------------------------------------
    // PARSE HOURLY FORECAST
    // ---------------------------------------------------------

    private List<HourForecast> parseForecast(JSONObject json)
            throws Exception {

        JSONObject hourly = json.getJSONObject("hourly");

        JSONArray times = hourly.getJSONArray("time");
        JSONArray temperatures =
                hourly.getJSONArray("temperature_2m");

        JSONArray humidities =
                hourly.getJSONArray("relative_humidity_2m");

        JSONArray uvValues =
                hourly.getJSONArray("uv_index");

        List<HourForecast> results = new ArrayList<>();

        TimeZone forecastTimeZone = TimeZone.getTimeZone(
                json.optString("timezone", "GMT")
        );

        SimpleDateFormat inputFormat =
                new SimpleDateFormat(
                        "yyyy-MM-dd'T'HH:mm",
                        Locale.US
                );

        inputFormat.setTimeZone(forecastTimeZone);

        SimpleDateFormat dateFormat =
                new SimpleDateFormat(
                        "yyyy-MM-dd",
                        Locale.US
                );

        dateFormat.setTimeZone(forecastTimeZone);

        Calendar now = Calendar.getInstance(forecastTimeZone);

        String today = dateFormat.format(now.getTime());

        Date currentTime = now.getTime();

        SimpleDateFormat displayTime =
                new SimpleDateFormat(
                        "h a",
                        Locale.getDefault()
                );

        displayTime.setTimeZone(forecastTimeZone);

        for (int i = 0; i < times.length(); i++) {

            String timeString = times.getString(i);

            Date forecastDate = inputFormat.parse(timeString);

            if (forecastDate == null) continue;

            if (!dateFormat.format(forecastDate).equals(today)) {
                continue;
            }

            if (forecastDate.before(currentTime)) {
                continue;
            }

            HourForecast hour = new HourForecast();

            hour.dateTime = forecastDate;
            hour.time = displayTime.format(forecastDate);

            hour.temperature = temperatures.optDouble(i);
            hour.humidity = humidities.optDouble(i);

            // Actual hourly UV index supplied by Open-Meteo.
            hour.uv = uvValues.optDouble(i);

            hour.heatIndex = calculateHeatIndex(
                    hour.temperature,
                    hour.humidity
            );

            determineRisk(hour);

            results.add(hour);
        }

        return results;
    }

    // ---------------------------------------------------------
    // HEAT INDEX CALCULATION
    // NOAA ROTHFUS REGRESSION
    // ---------------------------------------------------------

    private double calculateHeatIndex(
            double temperatureC,
            double humidity
    ) {

        if (temperatureC < 26.7) {
            return temperatureC;
        }

        double temperatureF =
                (temperatureC * 9.0 / 5.0) + 32.0;

        double heatIndexF =
                -42.379
                        + 2.04901523 * temperatureF
                        + 10.14333127 * humidity
                        - 0.22475541 * temperatureF * humidity
                        - 0.00683783 * temperatureF * temperatureF
                        - 0.05481717 * humidity * humidity
                        + 0.00122874 * temperatureF * temperatureF * humidity
                        + 0.00085282 * temperatureF * humidity * humidity
                        - 0.00000199 * temperatureF * temperatureF
                        * humidity * humidity;

        if (humidity < 13 &&
                temperatureF >= 80 &&
                temperatureF <= 112) {

            heatIndexF -=
                    ((13 - humidity) / 4)
                            * Math.sqrt(
                            (17 - Math.abs(temperatureF - 95)) / 17
                    );
        }

        if (humidity > 85 &&
                temperatureF >= 80 &&
                temperatureF <= 87) {

            heatIndexF +=
                    ((humidity - 85) / 10)
                            * ((87 - temperatureF) / 5);
        }

        return (heatIndexF - 32.0) * 5.0 / 9.0;
    }

    // ---------------------------------------------------------
    // ENVIRONMENTAL RISK CLASSIFICATION
    // ---------------------------------------------------------

    private void determineRisk(HourForecast hour) {

        if (hour.heatIndex > 41 || hour.uv >= 11) {

            hour.risk = "Danger";
            hour.riskColor = 0xFFFF6464;

        } else if (hour.heatIndex >= 33 || hour.uv >= 6) {

            hour.risk = "High";
            hour.riskColor = 0xFFFFA45B;

        } else if (hour.heatIndex >= 27 || hour.uv >= 3) {

            hour.risk = "Caution";
            hour.riskColor = 0xFFFFD166;

        } else {

            hour.risk = "Low";
            hour.riskColor = 0xFF78D99A;
        }
    }

    // ---------------------------------------------------------
    // DISPLAY FORECAST
    // ---------------------------------------------------------

    private void displayForecast(List<HourForecast> forecasts) {

        saferTimesContainer.removeAllViews();
        hourlyForecastContainer.removeAllViews();

        forecastDateText.setText(
                "Today's hourly forecast • "
                        + new SimpleDateFormat(
                        "MMMM d, yyyy",
                        Locale.getDefault()
                ).format(new Date())
        );

        displaySaferTimes(forecasts);
        displayHourlyForecast(forecasts);
    }

    // ---------------------------------------------------------
    // FIND SAFER OUTDOOR TIME WINDOWS
    // ---------------------------------------------------------

    private void displaySaferTimes(
            List<HourForecast> forecasts
    ) {

        List<HourForecast> currentWindow =
                new ArrayList<>();

        List<List<HourForecast>> safeWindows =
                new ArrayList<>();

        for (HourForecast hour : forecasts) {

            // Both conditions must be met.
            boolean safe =
                    hour.heatIndex < 27 &&
                            hour.uv < 3;

            if (safe) {

                currentWindow.add(hour);

            } else {

                if (currentWindow.size() >= 2) {

                    safeWindows.add(
                            new ArrayList<>(currentWindow)
                    );
                }

                currentWindow.clear();
            }
        }

        if (currentWindow.size() >= 2) {
            safeWindows.add(currentWindow);
        }

        if (safeWindows.isEmpty()) {

            addInfoCard(
                    saferTimesContainer,
                    "No recommended safer times",
                    "No consecutive hours currently meet both the low-heat and low-UV criteria. Consider postponing outdoor activities or reducing exposure."
            );

            return;
        }

        for (List<HourForecast> window : safeWindows) {

            String start = window.get(0).time;

            String end = getEndTime(
                    window.get(window.size() - 1)
            );

            String range = start + " – " + end;

            double averageUV = 0;
            double averageHeat = 0;

            for (HourForecast hour : window) {

                averageUV += hour.uv;
                averageHeat += hour.heatIndex;
            }

            averageUV /= window.size();
            averageHeat /= window.size();

            String details = String.format(
                    Locale.getDefault(),
                    "Average UV Index: %.1f  •  Average heat index: %.1f°C",
                    averageUV,
                    averageHeat
            );

            addRecommendationCard(
                    range,
                    details
            );
        }
    }

    private String getEndTime(HourForecast lastHour) {

        Calendar calendar = Calendar.getInstance();

        calendar.setTime(lastHour.dateTime);

        calendar.add(Calendar.HOUR_OF_DAY, 1);

        return new SimpleDateFormat(
                "h a",
                Locale.getDefault()
        ).format(calendar.getTime());
    }

    // ---------------------------------------------------------
    // DISPLAY HOURLY FORECAST
    // ---------------------------------------------------------

    private void displayHourlyForecast(
            List<HourForecast> forecasts
    ) {

        for (HourForecast hour : forecasts) {

            LinearLayout row = new LinearLayout(
                    requireContext()
            );

            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            row.setPadding(
                    0,
                    dp(13),
                    0,
                    dp(13)
            );

            TextView time = createText(
                    hour.time,
                    12,
                    0xFFE8E8EC
            );

            TextView uv = createText(
                    String.format(
                            Locale.getDefault(),
                            "%.1f",
                            hour.uv
                    ),
                    12,
                    getUvColor(hour.uv)
            );

            TextView heat = createText(
                    String.format(
                            Locale.getDefault(),
                            "%.1f°C",
                            hour.heatIndex
                    ),
                    12,
                    0xFFE8E8EC
            );

            TextView risk = createText(
                    hour.risk,
                    11,
                    hour.riskColor
            );

            time.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                    )
            );

            uv.setGravity(Gravity.CENTER);

            uv.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            0.8f
                    )
            );

            heat.setGravity(Gravity.CENTER);

            heat.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                    )
            );

            risk.setGravity(Gravity.END);

            risk.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1.2f
                    )
            );

            row.addView(time);
            row.addView(uv);
            row.addView(heat);
            row.addView(risk);

            hourlyForecastContainer.addView(row);

            View divider = new View(requireContext());

            divider.setBackgroundColor(0xFF343841);

            hourlyForecastContainer.addView(
                    divider,
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(1)
                    )
            );
        }
    }

    // ---------------------------------------------------------
    // RECOMMENDATION CARD
    // ---------------------------------------------------------

    private void addRecommendationCard(
            String range,
            String details
    ) {

        LinearLayout card = new LinearLayout(
                requireContext()
        );

        card.setOrientation(LinearLayout.VERTICAL);

        card.setPadding(
                dp(16),
                dp(15),
                dp(16),
                dp(15)
        );

        card.setBackgroundColor(0xFF22272B);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        params.bottomMargin = dp(10);

        card.setLayoutParams(params);

        TextView title = createText(
                range,
                19,
                0xFF78D99A
        );

        title.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        TextView status = createText(
                "RECOMMENDED",
                10,
                0xFF78D99A
        );

        status.setPadding(
                0,
                dp(5),
                0,
                dp(5)
        );

        TextView description = createText(
                details,
                11,
                0xFFA5A5AE
        );

        card.addView(title);
        card.addView(status);
        card.addView(description);

        saferTimesContainer.addView(card);
    }

    // ---------------------------------------------------------
    // INFORMATION CARD
    // ---------------------------------------------------------

    private void addInfoCard(
            LinearLayout container,
            String titleText,
            String descriptionText
    ) {

        LinearLayout card = new LinearLayout(
                requireContext()
        );

        card.setOrientation(LinearLayout.VERTICAL);

        card.setPadding(
                dp(16),
                dp(15),
                dp(16),
                dp(15)
        );

        card.setBackgroundColor(0xFF22272B);

        TextView title = createText(
                titleText,
                15,
                0xFFE8E8EC
        );

        title.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        TextView description = createText(
                descriptionText,
                12,
                0xFFA5A5AE
        );

        LinearLayout.LayoutParams descriptionParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        descriptionParams.topMargin = dp(7);

        description.setLayoutParams(descriptionParams);

        card.addView(title);
        card.addView(description);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(10);

        container.addView(card, cardParams);
    }

    // ---------------------------------------------------------
    // TEXT HELPERS
    // ---------------------------------------------------------

    private TextView createText(
            String value,
            int size,
            int color
    ) {

        TextView text = new TextView(
                requireContext()
        );

        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);

        return text;
    }

    private int getUvColor(double uv) {

        if (uv >= 8) return 0xFFFF6464;
        if (uv >= 6) return 0xFFFFA45B;
        if (uv >= 3) return 0xFFFFD166;

        return 0xFF78D99A;
    }

    private int dp(int value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    // ---------------------------------------------------------
    // ERROR DISPLAY
    // ---------------------------------------------------------

    private void showError(String message) {

        if (!isAdded()) return;

        statusText.setText(message);

        saferTimesContainer.removeAllViews();
        hourlyForecastContainer.removeAllViews();

        addInfoCard(
                saferTimesContainer,
                "Forecast unavailable",
                message
        );
    }

    // ---------------------------------------------------------
    // CLEANUP
    // ---------------------------------------------------------

    @Override
    public void onDestroyView() {

        if (locationListener != null &&
                locationManager != null) {

            try {
                locationManager.removeUpdates(locationListener);
            } catch (SecurityException ignored) {
            }

            locationListener = null;
        }

        mainHandler.removeCallbacksAndMessages(null);

        super.onDestroyView();
    }

    @Override
    public void onDestroy() {

        executor.shutdownNow();

        super.onDestroy();
    }
}
