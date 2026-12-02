
package com.example.coen390.fridgefriends.network;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.example.coen390.fridgefriends.controller.SensorHistory;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

// For the esp32 communication using HTTP
public class ESP32Receiver
{

    private static final String TAG = "ESP32_DATA";

    private static volatile Endpoint cachedEndpoint;

    // ==============================
    // CACHED SENSOR ENDPOINT
    // ==============================
    private static final class Endpoint {
        final String name;
        final URL url;
        final long expiresAt = SystemClock.elapsedRealtime() + 60_000;

        Endpoint(String name, URL url) {
            this.name = name;
            this.url = url;
        }
    }

    // Sensor readings
    private static double temperature;
    private static double humidity;
    private static double pressure;
    private static double gasResistance;

    private static int eco2;
    private static int tvoc;
    private static int mq3Raw;

    // ==============================
    // SENSOR REQUEST
    // ==============================
    public static void receiveData(Context context, String name, ReceiveCallback callback)
    {

        new Thread(() -> {

            boolean success = false;
            Endpoint endpoint = null;
            HttpURLConnection connection = null;

            try
            {
                if (name == null) {
                    return;
                }
                endpoint = cachedEndpoint;
                if (endpoint == null || !endpoint.name.equals(name)
                        || SystemClock.elapsedRealtime() >= endpoint.expiresAt) {
                    URL discovered = Esp32Discovery.find(context, name);
                    if (discovered == null) {
                        return;
                    }
                    endpoint = new Endpoint(name, discovered);
                    cachedEndpoint = endpoint;
                }

                connection = (HttpURLConnection)
                        endpoint.url.openConnection();

                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod("GET"); // get method
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);

                BufferedReader reader =
                        new BufferedReader(
                                new InputStreamReader(
                                        connection.getInputStream()
                                )
                        );

                StringBuilder response = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null)
                {
                    response.append(line);
                }

                reader.close();

                JSONObject data =
                        new JSONObject(response.toString());

                // Store sensor readings
                temperature = data.optDouble("temperature", Double.NaN);
                humidity = data.optDouble("humidity", Double.NaN);
                pressure = data.optDouble("pressure", Double.NaN);
                gasResistance = data.optDouble("gasResistance", Double.NaN);

                eco2 = integerReading(data, "eco2");
                tvoc = integerReading(data, "tvoc");
                mq3Raw = integerReading(data, "mq3Raw");

                success = true;
                try {
                    SensorHistory.get(context).record(name, System.currentTimeMillis(), temperature,
                            humidity, tvoc, eco2, mq3Raw, gasResistance, pressure);
                } catch (android.database.SQLException error) {
                    Log.e(TAG, "Unable to save sensor history", error);
                }
                // Testing purposes always show the data here
                Log.d(TAG, "Temperature: " + temperature + " C");
                Log.d(TAG, "Humidity: " + humidity + " %");
                Log.d(TAG, "Pressure: " + pressure + " hPa");
                Log.d(TAG, "Gas Resistance: " + gasResistance + " kOhms");
                Log.d(TAG, "eCO2: " + eco2 + " ppm");
                Log.d(TAG, "TVOC: " + tvoc + " ppb");
                Log.d(TAG, "MQ-3: " + mq3Raw);

            }
            catch (Exception e)
            {

                if (cachedEndpoint == endpoint) {
                    cachedEndpoint = null;
                }
                Log.e(TAG, "Failed to receive ESP32 data", e);

            }
            finally
            {
                if (connection != null)
                {
                    connection.disconnect();
                }

                callback.onComplete(success);
            }

        }).start();
    }

    // ==============================
    // GETTERS
    // ==============================

    // Connection loss
    public interface ReceiveCallback
    {
        void onComplete(boolean success);
    }

    private static int integerReading(JSONObject data, String key) {
        double value = data.optDouble(key, Double.NaN);
        return value >= 0 && value <= Integer.MAX_VALUE && value == Math.rint(value) ? (int) value : -1;
    }

    public static double getTemperature()
    {
        return temperature;
    }

    public static double getHumidity()
    {
        return humidity;
    }

    public static double getPressure()
    {
        return pressure;
    }

    public static double getGasResistance()
    {
        return gasResistance;
    }

    public static int getEco2()
    {
        return eco2;
    }

    public static int getTvoc()
    {
        return tvoc;
    }

    public static int getMq3Raw()
    {
        return mq3Raw;
    }
}
