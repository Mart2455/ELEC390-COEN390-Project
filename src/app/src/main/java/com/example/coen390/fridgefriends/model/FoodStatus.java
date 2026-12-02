package com.example.coen390.fridgefriends.model;

import android.content.Context;
import com.example.coen390.fridgefriends.MonitoringState;
import com.example.coen390.fridgefriends.alert.Sensor;
import com.example.coen390.fridgefriends.controller.DatabaseHelper;
import com.example.coen390.fridgefriends.network.Esp32Discovery;
import java.util.List;

/** Prototype food status rules for the app's single sensor endpoint. */
public enum FoodStatus {
    NORMAL,
    CHECK_FOOD,
    READING_UNAVAILABLE;

    public static final String LIVE_DEVICE = "Device 1";

    public static FoodStatus evaluate(String tracker, String assignedDevice, boolean freshReadings,
                                      double temperature, int tvoc, int daysUntilExpiry) {
        if (!LIVE_DEVICE.equals(tracker) || !LIVE_DEVICE.equals(assignedDevice) || !freshReadings
                || !Sensor.TEMPERATURE.isValid(temperature) || !Sensor.TVOC.isValid(tvoc)) {
            return READING_UNAVAILABLE;
        }
        if (daysUntilExpiry <= 0 || Sensor.TEMPERATURE.isAbnormal(temperature)
                || Sensor.TVOC.isAbnormal(tvoc)) {
            return CHECK_FOOD;
        }
        return NORMAL;
    }

    public static boolean isDeviceExpiredOrSpoiled(Context context, String deviceName, MonitoringState.Snapshot state) {
        if (context == null || deviceName == null) return false;

        DatabaseHelper db = DatabaseHelper.getInstance(context);
        List<GroceryItem> items = db.getItemsByDevice(deviceName);
        if (items != null) {
            for (GroceryItem item : items) {
                if (DateParser.isExpired(item.getExpiryDate())) {
                    return true;
                }
            }
        }

        String sensorDevice = Esp32Discovery.deviceForFridge(context, deviceName);
        if (state != null && state.connected && sensorDevice != null && sensorDevice.equals(state.deviceId)) {
            if (Sensor.TEMPERATURE.isAbnormal(state.temperature) || Sensor.TVOC.isAbnormal(state.tvoc)) {
                return true;
            }
        }
        return false;
    }
}
