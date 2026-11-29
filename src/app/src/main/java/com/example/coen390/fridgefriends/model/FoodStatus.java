package com.example.coen390.fridgefriends.model;

import com.example.coen390.fridgefriends.alert.Sensor;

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
}
