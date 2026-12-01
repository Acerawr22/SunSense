
package com.example.sunsense;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SaferTimesForecast {

    public interface Callback {
        void onResult(String result);
        void onError(String message);
    }

    private static final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private static final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private static class ForecastHour {
        Date date;
        double temperature;
        double humidity;
        double heatIndex;
        double uvIndex;
        int heatLevel;
        int uvLevel;

        int overallLevel() {
            return Math.max(heatLevel, uvLevel);
        }
    }

    public static void fetch(
            double latitude,
            double longitude,
            Callback callback) {

        executor.execute(() -> {

            HttpURLConnection connection = null;

            try {
                String urlString =
                        "https://api.open-meteo.com/v1/forecast"
                                + "?latitude=" + latitude
                                + "&longitude=" + longitude
                                + "&hourly=temperature_2m,relative_humidity_2m,uv_index"
                                + "&forecast_days=1"
                                + "&timezone=auto";

                connection = (HttpURLConnection)
                        new URL(urlString).openConnection();

                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);

                int responseCode = connection.getResponseCode();

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    throw new Exception(
                            "Weather service returned HTTP " + responseCode
                    );
                }

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream())
                );

                StringBuilder response = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }

                reader.close();

                JSONObject root = new JSONObject(response.toString());
                JSONObject hourly = root.getJSONObject("hourly");

                JSONArray times = hourly.getJSONArray("time");
                JSONArray temperatures =
                        hourly.getJSONArray("temperature_2m");
                JSONArray humidities =
                        hourly.getJSONArray("relative_humidity_2m");
                JSONArray uvValues =
                        hourly.getJSONArray("uv_index");

                TimeZone timeZone = TimeZone.getTimeZone(
                        root.optString(
                                "timezone",
                                TimeZone.getDefault().getID()
                        )
                );

                SimpleDateFormat parser = new SimpleDateFormat(
                        "yyyy-MM-dd'T'HH:mm",
                        Locale.US
                );

                parser.setTimeZone(timeZone);

                Calendar currentHour = Calendar.getInstance(timeZone);
                currentHour.set(Calendar.MINUTE, 0);
                currentHour.set(Calendar.SECOND, 0);
                currentHour.set(Calendar.MILLISECOND, 0);

                Date startTime = currentHour.getTime();

                List<ForecastHour> hours = new ArrayList<>();

                for (int i = 0; i < times.length(); i++) {

                    if (temperatures.isNull(i)
                            || humidities.isNull(i)
                            || uvValues.isNull(i)) {
                        continue;
                    }

                    Date date = parser.parse(times.optString(i, ""));

                    if (date == null || date.before(startTime)) {
                        continue;
                    }

                    ForecastHour hour = new ForecastHour();

                    hour.date = date;
                    hour.temperature = temperatures.getDouble(i);
                    hour.humidity = humidities.getDouble(i);
                    hour.uvIndex = uvValues.getDouble(i);

                    hour.heatIndex = calculateHeatIndex(
                            hour.temperature,
                            hour.humidity
                    );

                    hour.heatLevel = getHeatLevel(hour.heatIndex);
                    hour.uvLevel = getUVLevel(hour.uvIndex);

                    hours.add(hour);
                }

                if (hours.isEmpty()) {
                    throw new Exception(
                            "No hourly forecast data is available."
                    );
                }

                String result = buildForecast(hours, timeZone);

                mainHandler.post(() -> callback.onResult(result));

            } catch (Exception e) {

                String message = e.getMessage();

                if (message == null || message.trim().isEmpty()) {
                    message = "Check your internet connection and try again.";
                }

                String error = message;

                mainHandler.post(() -> callback.onError(error));

            } finally {

                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static double calculateHeatIndex(
            double temperatureC,
            double humidity) {

        double temperatureF = temperatureC * 9.0 / 5.0 + 32.0;

        if (temperatureF < 80.0 || humidity < 40.0) {
            return temperatureC;
        }

        double hi = -42.379
                + 2.04901523 * temperatureF
                + 10.14333127 * humidity
                - 0.22475541 * temperatureF * humidity
                - 0.00683783 * temperatureF * temperatureF
                - 0.05481717 * humidity * humidity
                + 0.00122874 * temperatureF * temperatureF * humidity
                + 0.00085282 * temperatureF * humidity * humidity
                - 0.00000199 * temperatureF * temperatureF
                * humidity * humidity;

        return Math.max(
                temperatureC,
                (hi - 32.0) * 5.0 / 9.0
        );
    }

    private static int getHeatLevel(double heatIndex) {

        if (heatIndex < 27.0) return 1;
        if (heatIndex < 32.0) return 2;
        if (heatIndex <= 41.0) return 3;

        return 4;
    }

    private static int getUVLevel(double uvIndex) {

        if (uvIndex < 3.0) return 1;
        if (uvIndex < 6.0) return 2;
        if (uvIndex < 8.0) return 3;

        return 4;
    }

    private static String getRiskLabel(int level) {

        switch (level) {
            case 1: return "Normal";
            case 2: return "Caution";
            case 3: return "Warning";
            default: return "Danger";
        }
    }

    private static String buildForecast(
            List<ForecastHour> hours,
            TimeZone timeZone) {

        ForecastHour current = hours.get(0);
        ForecastHour highestHeat = hours.get(0);
        ForecastHour highestUV = hours.get(0);

        for (ForecastHour hour : hours) {

            if (hour.heatIndex > highestHeat.heatIndex) {
                highestHeat = hour;
            }

            if (hour.uvIndex > highestUV.uvIndex) {
                highestUV = hour;
            }
        }

        JSONObject result = new JSONObject();

        try {
            result.put("heat", String.format(
                    Locale.getDefault(),
                    "%.1f°C",
                    current.heatIndex
            ));

            result.put("heatRisk", getRiskLabel(current.heatLevel));
            result.put("heatLevel", current.heatLevel);

            result.put("uv", String.format(
                    Locale.getDefault(),
                    "%.1f",
                    current.uvIndex
            ));

            result.put("uvRisk", getRiskLabel(current.uvLevel));
            result.put("uvLevel", current.uvLevel);

            result.put("heatTime", formatTime(current.date, timeZone));
            result.put("uvTime", formatTime(current.date, timeZone));

            result.put(
                    "summary",
                    "Next forecast hour: "
                            + formatTime(current.date, timeZone)
                            + "\nTemperature: "
                            + String.format(
                            Locale.getDefault(),
                            "%.1f°C",
                            current.temperature
                    )
                            + " | Humidity: "
                            + String.format(
                            Locale.getDefault(),
                            "%.0f%%",
                            current.humidity
                    )
                            + "\nToday's peak forecast heat: "
                            + String.format(
                            Locale.getDefault(),
                            "%.1f°C",
                            highestHeat.heatIndex
                    )
                            + " at "
                            + formatTime(highestHeat.date, timeZone)
                            + "\nToday's peak forecast UV: "
                            + String.format(
                            Locale.getDefault(),
                            "%.1f",
                            highestUV.uvIndex
                    )
                            + " at "
                            + formatTime(highestUV.date, timeZone)
            );

            result.put(
                    "morning",
                    getBestWindow(hours, 5, 12, timeZone)
            );

            result.put(
                    "afternoon",
                    getBestWindow(hours, 12, 18, timeZone)
            );

        } catch (Exception e) {
            return "{}";
        }

        return result.toString();
    }

    private static String getBestWindow(
            List<ForecastHour> hours,
            int startHour,
            int endHour,
            TimeZone timeZone) {

        List<ForecastHour> candidates = new ArrayList<>();

        for (ForecastHour hour : hours) {

            Calendar calendar = Calendar.getInstance(timeZone);
            calendar.setTime(hour.date);

            int hourOfDay = calendar.get(Calendar.HOUR_OF_DAY);

            if (hourOfDay >= startHour && hourOfDay < endHour) {
                candidates.add(hour);
            }
        }

        if (candidates.isEmpty()) {
            return "No remaining forecast hours";
        }

        // Prefer Normal, then Caution, then Warning, then Danger.
        int bestLevel = 5;

        for (ForecastHour hour : candidates) {
            bestLevel = Math.min(bestLevel, hour.overallLevel());
        }

        List<ForecastHour> bestHours = new ArrayList<>();

        for (ForecastHour hour : candidates) {
            if (hour.overallLevel() == bestLevel) {
                bestHours.add(hour);
            }
        }

        // Select the longest consecutive window at the best risk level.
        List<ForecastHour> longestWindow = new ArrayList<>();
        List<ForecastHour> currentWindow = new ArrayList<>();

        for (ForecastHour hour : bestHours) {

            if (currentWindow.isEmpty()) {
                currentWindow.add(hour);
            } else {

                Date previous =
                        currentWindow.get(currentWindow.size() - 1).date;

                if (hour.date.getTime() - previous.getTime()
                        == 60L * 60L * 1000L) {

                    currentWindow.add(hour);

                } else {

                    if (currentWindow.size() > longestWindow.size()) {
                        longestWindow = new ArrayList<>(currentWindow);
                    }

                    currentWindow.clear();
                    currentWindow.add(hour);
                }
            }
        }

        if (currentWindow.size() > longestWindow.size()) {
            longestWindow = currentWindow;
        }

        ForecastHour first = longestWindow.get(0);
        ForecastHour last = longestWindow.get(longestWindow.size() - 1);

        Calendar end = Calendar.getInstance(timeZone);
        end.setTime(last.date);
        end.add(Calendar.HOUR_OF_DAY, 1);

        return formatTime(first.date, timeZone)
                + " – "
                + formatTime(end.getTime(), timeZone)
                + "\n"
                + getRiskLabel(bestLevel)
                + " conditions";
    }

    private static String formatTime(
            Date date,
            TimeZone timeZone) {

        SimpleDateFormat display = new SimpleDateFormat(
                "h:mm a",
                Locale.getDefault()
        );

        display.setTimeZone(timeZone);

        return display.format(date);
    }
}
