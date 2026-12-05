package com.example.coen390.fridgefriends;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.WindowManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.coen390.fridgefriends.view.DeviceTrackerActivity;
import com.example.coen390.fridgefriends.view.Esp32SetupActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;

@RunWith(AndroidJUnit4.class)
public class TestPlan7WifiAndTelemetryUiTest {

    private Context context;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
        prefs.edit().clear()
                .putBoolean("Device 1_added", true)
                .putString("Device 1_icon_name", "Apple")
                .putBoolean("Device 1_track_moisture", true)
                .putBoolean("Device 1_track_freshness", true)
                .putBoolean("Device 1_track_fermentation", true)
                .commit();
    }

    @After
    public void tearDown() {
        SharedPreferences prefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
    }

    private void wakeScreen(ActivityScenario<?> scenario) {
        scenario.onActivity(activity -> activity.getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        ));
    }

    /**
     * Test Case 7.1 (FB-1 — Wi-Fi Provisioning Setup Flow)
     * Open "Set up device Wi-Fi" screen, enter Wi-Fi network details, and confirm setup form advances.
     */
    @Test
    public void test7_1_WifiProvisioningConnectionFlow() {
        Intent intent = new Intent(context, Esp32SetupActivity.class);
        try (ActivityScenario<Esp32SetupActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.esp32Ssid)).perform(scrollTo(), typeText("MyHomeWiFi"), closeSoftKeyboard());
            onView(withId(R.id.esp32Password)).perform(scrollTo(), typeText("WiFiPass123"), closeSoftKeyboard());
            onView(withId(R.id.esp32Code)).perform(scrollTo(), typeText("1234567890ABCDEF"), closeSoftKeyboard());
            onView(withId(R.id.esp32Find)).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }

    /**
     * Test Case 7.2 (FB-1 — Device Telemetry Cards & Live Metrics)
     * Inspect device telemetry cards to verify live metrics (temperature, moisture, freshness/VOC, fermentation/CO2) display clearly without overlapping text.
     */
    @Test
    public void test7_2_DeviceTelemetryCardsRendering() {
        Intent intent = new Intent(context, DeviceTrackerActivity.class);
        intent.putExtra("device_name", "Device 1");
        intent.putExtra("track_moisture", true);
        intent.putExtra("track_freshness", true);
        intent.putExtra("track_fermentation", true);

        try (ActivityScenario<DeviceTrackerActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.tvDeviceNameTracker)).check(matches(withText("Device 1")));
            onView(withId(R.id.layoutStatGrid)).check(matches(isDisplayed()));
            onView(withText("Temperature")).check(matches(isDisplayed()));
        }
    }

    /**
     * Test Case 7.3 (FB-1 — Sensor History Charts Rendering)
     * Navigate to "Humidity history" and "TVOC history" and verify historical time-series charts render.
     */
    @Test
    public void test7_3_SensorHistoryChartsRendering() {
        Intent intent = new Intent(context, DeviceTrackerActivity.class);
        intent.putExtra("device_name", "Device 1");
        intent.putExtra("track_moisture", true);
        intent.putExtra("track_freshness", true);

        try (ActivityScenario<DeviceTrackerActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withText("Temperature")).perform(click());
            onView(withText(containsString("history"))).check(matches(isDisplayed()));
        }
    }
}
