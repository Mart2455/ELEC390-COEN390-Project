package com.example.coen390.fridgefriends;

import com.example.coen390.fridgefriends.model.FoodStatus;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FoodStatusTest {
    @Test
    public void validReadingsAtThresholdsAreNormal() {
        assertEquals(FoodStatus.NORMAL, status(true, 4.0, 1000, 1));
    }

    @Test
    public void abnormalSensorOrDueExpiryPromptsCheck() {
        assertEquals(FoodStatus.CHECK_FOOD, status(true, 4.1, 100, 1));
        assertEquals(FoodStatus.CHECK_FOOD, status(true, 4.0, 1001, 1));
        assertEquals(FoodStatus.CHECK_FOOD, status(true, 4.0, 100, 0));
        assertEquals(FoodStatus.CHECK_FOOD, status(true, 4.0, 100, -1));
    }

    @Test
    public void missingInvalidDisconnectedAndStaleReadingsAreUnavailable() {
        assertEquals(FoodStatus.READING_UNAVAILABLE, status(true, Double.NaN, 100, 1));
        assertEquals(FoodStatus.READING_UNAVAILABLE, status(true, 4.0, -1, 1));
        assertEquals(FoodStatus.READING_UNAVAILABLE, status(true, 4.0, 2000, 1));
        assertEquals(FoodStatus.READING_UNAVAILABLE, status(false, 4.0, 100, 0));
    }

    @Test
    public void liveReadingsAreIsolatedToItemsAssignedToDeviceOne() {
        assertEquals(FoodStatus.READING_UNAVAILABLE,
                FoodStatus.evaluate("Device 2", "Device 2", true, 4.0, 100, 1));
        assertEquals(FoodStatus.READING_UNAVAILABLE,
                FoodStatus.evaluate("Device 1", "Device 2", true, 4.0, 100, 1));
        assertEquals(FoodStatus.READING_UNAVAILABLE,
                FoodStatus.evaluate("Device 2", "Device 1", true, 4.0, 100, 1));
    }

    private static FoodStatus status(boolean fresh, double temperature, int tvoc, int days) {
        return FoodStatus.evaluate("Device 1", "Device 1", fresh, temperature, tvoc, days);
    }
}
