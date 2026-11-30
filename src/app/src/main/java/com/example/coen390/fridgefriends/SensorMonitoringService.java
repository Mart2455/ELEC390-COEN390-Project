package com.example.coen390.fridgefriends;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.example.coen390.fridgefriends.network.ESP32Receiver;

import android.content.SharedPreferences;
import com.example.coen390.fridgefriends.alert.AlertChecker;
import com.example.coen390.fridgefriends.alert.AlertConfig;
import com.example.coen390.fridgefriends.alert.Sensor;
import java.util.List;
import com.example.coen390.fridgefriends.alert.AlertNotifier;

public class SensorMonitoringService extends Service
{

    // Used to have the monitoring run in a loop
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean monitoring = false;

    //remembers the alert state of every device and sensor
    private final AlertChecker alertChecker = new AlertChecker();

    //shows the notif when an alert starts
    private AlertNotifier alertNotifier;
    private static final String[] DEVICES = {"Device 1", "Device 2", "Device 3"};

    // ==============================
    // SENSOR POLLING
    // ==============================

    private final Runnable pollSensors = new Runnable() {
        @Override
        public void run()
        {
            // no currently monitoring
            if (!monitoring)
                return;

            ESP32Receiver.receiveData(getApplicationContext(), success -> {

                if (success) {
                    Log.d("SensorMonitoring",
                            "Humidity: " + ESP32Receiver.getHumidity()
                                    + ", TVOC: " + ESP32Receiver.getTvoc()
                                    + ", eCO2: " + ESP32Receiver.getEco2()
                                    + ", MQ3: " + ESP32Receiver.getMq3Raw());
                } else {
                    Log.e("SensorMonitoring", "Request failed");
                }
                handler.post(() -> {
                    if (monitoring)
                    {
                        MonitoringState.publish(success);

                        //check the new reading for every added device
                        if (success)
                            checkAlerts();

                        handler.postDelayed(this, 5000);
                    }
                });
            });
        }
    };


    @Override
    public int onStartCommand(Intent intent, int flags, int startId)
    {

        Log.d("SensorMonitoring", "Service started");
        Notification notification = new NotificationCompat.Builder(this, "sensor_monitoring")
                .setContentTitle("Sensor monitoring")
                .setContentText("Monitoring your selected device")
                .setSmallIcon(R.drawable.baseline_add_24)
                .setOngoing(true)
                .build();


        startForeground(1, notification);


        // Call happens once, need to make this inside a loop run
//        ESP32Receiver.receiveData(() -> {
//            double humidity = ESP32Receiver.getHumidity();
//            int tvoc = ESP32Receiver.getTvoc();
//            int eco2 = ESP32Receiver.getEco2();
//            int mq3Raw = ESP32Receiver.getMq3Raw();
//
//            Log.d("SensorMonitoring",
//                    "Humidity: " + humidity
//                            + ", TVOC: " + tvoc
//                            + ", eCO2: " + eco2
//                            + ", MQ3: " + mq3Raw);
//        });
        // Start one polling loop, even if Save is pressed again.
        if (!monitoring)
        {
            monitoring = true;
            handler.post(pollSensors);
        }
        return START_NOT_STICKY;
    }



    @Override
    public void onCreate()
    {
        // When the device is setup, we launch on create that picks up the sensor readings
        super.onCreate();
        alertNotifier = new AlertNotifier(this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        {
            NotificationChannel channel = new NotificationChannel(
                    "sensor_monitoring",
                    "Sensor monitoring",
                    NotificationManager.IMPORTANCE_LOW
            );

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy()
    {
        // Cancel scheduled polling and release resources.
        monitoring = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    private void checkAlerts() {
        SharedPreferences prefs = getSharedPreferences("DevicePrefs", MODE_PRIVATE);
        long now = System.currentTimeMillis();

        for (String device : DEVICES) {
            //if a device is removed, forget its alert
            if (!prefs.getBoolean(device + "_added", false)) {
                alertChecker.removeDevice(device);
                continue;
            }

            //sensor check what the user selected for a device
            List<Sensor> sensors = AlertConfig.getSensorsToCheck(
                    prefs.getBoolean(device + "_track_freshness", false),
                    prefs.getBoolean(device + "_track_moisture", false),
                    prefs.getBoolean(device + "_track_fermentation", false));

            for (Sensor sensor : sensors) {
                double reading = getReading(sensor);
                AlertChecker.Result result = alertChecker.check(device, sensor, reading, now, now);

                //only log when an alert starts or ends, not every reading
                if (result == AlertChecker.Result.ALERT_STARTED || result == AlertChecker.Result.ALERT_CLEARED)
                    Log.d("AlertChecker", device + " - " + sensor.getSensorName() + ": "
                            + reading + " " + sensor.getUnit() + " -> " + result);

                //send the notif only when the alert starts
                if (result == AlertChecker.Result.ALERT_STARTED)
                    alertNotifier.showAlert(device, sensor, reading);
            }
        }
    }

    //return latest value received from the device to this sensor
    private double getReading(Sensor sensor) {
        switch (sensor) {
            case TEMPERATURE: return ESP32Receiver.getTemperature();
            case HUMIDITY: return ESP32Receiver.getHumidity();
            case GAS_RESISTANCE: return ESP32Receiver.getGasResistance();
            case ECO2: return ESP32Receiver.getEco2();
            case TVOC: return ESP32Receiver.getTvoc();
            case ALCOHOL: return ESP32Receiver.getMq3Raw();
            default: return Double.NaN;
        }
    }

    @Override
    public IBinder onBind(Intent intent)
    {
        return null;
    }
}
