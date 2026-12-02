package com.example.coen390.fridgefriends;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.coen390.fridgefriends.controller.DatabaseHelper;
import com.example.coen390.fridgefriends.controller.SensorHistory;
import com.example.coen390.fridgefriends.alert.Sensor;
import com.example.coen390.fridgefriends.model.GroceryItem;
import com.example.coen390.fridgefriends.network.ESP32Receiver;
import com.example.coen390.fridgefriends.view.DeviceTrackerActivity;
import com.example.coen390.fridgefriends.view.MainActivity;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matcher;
import android.view.View;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.*;

/** Tests inject completed requests: no ESP32 or network connection is needed. */
@RunWith(AndroidJUnit4.class)
public class MonitoringUiTest {
    private Context context;
    private String sensorDevice;
    private Map<String, ?> savedPairing;
    private long lastSampleTime;
    private Map<String, ?> savedPreferences;
    private MonitoringState.Snapshot savedState;
    private final List<MonitoringState.Listener> observers = new ArrayList<>();
    private final Map<String, Object> savedReadings = new java.util.HashMap<>();

    private void onMain(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }

    @Before
    public void setUp() throws Exception
    {

        context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        context.stopService(new Intent(context, SensorMonitoringService.class));
        sensorDevice = "monitoring-test-" + UUID.randomUUID();
        SharedPreferences pairing = context.getSharedPreferences("Esp32Connection", Context.MODE_PRIVATE);
        savedPairing = pairing.getAll();
        assertTrue(pairing.edit().clear().putString("device_name", sensorDevice).commit());

        InstrumentationRegistry.getInstrumentation().waitForIdleSync();


        SharedPreferences prefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
        savedPreferences = prefs.getAll();
        // Prevent MainActivity from starting real HTTP polling during UI tests.
        assertTrue(prefs.edit().clear().commit());
        for (String name : new String[]{"humidity", "tvoc", "eco2", "mq3Raw", "temperature"})
        {
            Field field = ESP32Receiver.class.getDeclaredField(name);
            field.setAccessible(true);
            savedReadings.put(name, field.get(null));
        }


        Field latest = MonitoringState.class.getDeclaredField("latest");
        latest.setAccessible(true);
        savedState = (MonitoringState.Snapshot) latest.get(null);
        Constructor<MonitoringState.Snapshot> constructor = MonitoringState.Snapshot.class
                .getDeclaredConstructor(String.class, boolean.class, boolean.class, boolean.class,
                        double.class, int.class, int.class, int.class, double.class);
        constructor.setAccessible(true);
        MonitoringState.Snapshot initial = constructor.newInstance(null, false, false, false,
                Double.NaN, -1, -1, -1, Double.NaN);
        onMain(() -> {
            try { latest.set(null, initial); }
            catch (IllegalAccessException e) { throw new AssertionError(e); }
        });
    }

    @After
    public void tearDown() throws Exception {
        onMain(() -> {
            for (MonitoringState.Listener observer : observers) MonitoringState.removeObserver(observer);
        });
        Field latest = MonitoringState.class.getDeclaredField("latest");
        latest.setAccessible(true);
        onMain(() -> {
            try { latest.set(null, savedState); }
            catch (IllegalAccessException e) { throw new AssertionError(e); }
        });
        for (Map.Entry<String, Object> entry : savedReadings.entrySet()) {
            Field field = ESP32Receiver.class.getDeclaredField(entry.getKey());
            field.setAccessible(true);
            field.set(null, entry.getValue());
        }
        SharedPreferences.Editor editor = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE)
                .edit().clear();
        for (Map.Entry<String, ?> entry : savedPreferences.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Set) editor.putStringSet(key, (Set<String>) value);
        }
        assertTrue(editor.commit());
        SharedPreferences.Editor pairing = context.getSharedPreferences("Esp32Connection", Context.MODE_PRIVATE)
                .edit().clear();
        for (Map.Entry<String, ?> entry : savedPairing.entrySet()) {
            pairing.putString(entry.getKey(), (String) entry.getValue());
        }
        assertTrue(pairing.commit());
        SensorHistory.get(context).getWritableDatabase().delete("samples", "device=?",
                new String[]{sensorDevice});
    }

    private void success(double humidity, int tvoc) {
        long now = System.currentTimeMillis();
        // Keep insertion order deterministic even when two fake responses arrive in the same millisecond.
        lastSampleTime = Math.max(now, lastSampleTime + 1);
        SensorHistory.get(context).record(sensorDevice, lastSampleTime,
                3, humidity, tvoc, 800, 1500, Double.NaN, Double.NaN);
        onMain(() -> {
            try
            {
                String[] names = {"humidity", "tvoc", "eco2", "mq3Raw", "temperature"};
                Object[] values = {humidity, tvoc, 800, 1500, 3.0};

                for (int i = 0; i < names.length; i++)
                {
                    Field field = ESP32Receiver.class.getDeclaredField(names[i]);
                    field.setAccessible(true);
                    field.set(null, values[i]);
                }
                MonitoringState.publish(sensorDevice, true);
            }
            catch (ReflectiveOperationException e)
            {
                throw new AssertionError(e);
            }
        });
    }

    private ActivityScenario<DeviceTrackerActivity> openMoistureTracker() {
        return ActivityScenario.launch(new Intent(context, DeviceTrackerActivity.class)
                .putExtra("device_name", "Device 1")
                .putExtra("track_moisture", true));
    }

    @Test
    public void failurePreservesReadingsAndRecoveryReplacesThem()
    {
        List<MonitoringState.Snapshot> results = new ArrayList<>();

        MonitoringState.Listener listener = results::add;

        observers.add(listener);

        onMain(() -> MonitoringState.observe(listener));

        assertFalse(results.get(0).attempted);

        onMain(() -> MonitoringState.publish(sensorDevice, false));

        assertFalse(results.get(1).hasReadings);

        success(65.5, 120);

        onMain(() -> MonitoringState.publish(sensorDevice, false));

        MonitoringState.Snapshot failure = results.get(3);

        assertFalse(failure.connected);

        assertTrue(failure.hasReadings);

        assertEquals(65.5, failure.humidity, 0.001);

        success(42.0, 80);

        assertTrue(results.get(4).connected);

        assertEquals(42.0, results.get(4).humidity, 0.001);
    }

    @Test
    public void removedObserverStopsReceivingUpdatesAndNewObserverGetsLatest()
    {
        List<MonitoringState.Snapshot> first = new ArrayList<>();

        MonitoringState.Listener listener = first::add;

        onMain(() -> { MonitoringState.observe(listener); MonitoringState.removeObserver(listener); });
        success(42.0, 80);
        assertEquals(1, first.size());
        List<MonitoringState.Snapshot> second = new ArrayList<>();
        MonitoringState.Listener next = second::add;
        observers.add(next);
        onMain(() -> MonitoringState.observe(next));
        assertEquals(42.0, second.get(0).humidity, 0.001);
    }

    private Matcher<View> moistureField(int id) {
        return allOf(withId(id), isDescendantOfA(allOf(withId(R.id.sensorCard),
                hasDescendant(withText("Moisture")))));
    }

    private void awaitMoisture(int id, String text) {
        long deadline = android.os.SystemClock.uptimeMillis() + 3000;
        while (true) {
            try {
                onView(moistureField(id)).check(matches(withText(text)));
                return;
            } catch (AssertionError error) {
                if (android.os.SystemClock.uptimeMillis() >= deadline) throw error;
                android.os.SystemClock.sleep(50);
            }
        }
    }

    @Test
    public void historySurvivesReopenAndReconstructsRollingAverageAcrossRangeBoundary() {
        SensorHistory history = SensorHistory.get(context);
        long end = System.currentTimeMillis();
        String otherDevice = sensorDevice + "-other";
        try {
            history.record(sensorDevice, end - 60_000, 3, 20, 100, 800, 200, 50, 1000);
            history.record(sensorDevice, end - 55_000, 4, 40, 200, 900, 300, 60, 1001);
            history.record(sensorDevice, end - 5_000, 5, 80, 300, 1000, 400, 70, 1002);
            history.record(sensorDevice, end, 6, Double.NaN, 400, 1100, 500, 80, 1003);
            history.record(otherDevice, end, 1, 99, 0, 400, 0, 10, 1010);
            history.close();

            SensorHistory.Summary humidity = history.summarize(sensorDevice, Sensor.HUMIDITY, end);
            assertEquals(80, humidity.latest, 0.0001);
            assertEquals(60, humidity.average, 0.0001);
            assertEquals(99, history.summarize(otherDevice, Sensor.HUMIDITY, end).latest, 0.0001);
            assertTrue(Double.isNaN(history.summarize(sensorDevice, Sensor.HUMIDITY, end + 60_000).average));

            List<SensorHistory.Point> chart = history.read(sensorDevice, Sensor.HUMIDITY, end - 5_000, end);
            assertEquals(2, chart.size());
            assertEquals(80, chart.get(0).raw, 0.0001);
            assertEquals((20 + 40 + 80) / 3.0, chart.get(0).average, 0.0001);
            assertTrue(Double.isNaN(chart.get(1).raw));
            assertEquals(60, chart.get(1).average, 0.0001);
            assertEquals(500, history.summarize(sensorDevice, Sensor.ALCOHOL, end).latest, 0.0001);
        } finally {
            history.getWritableDatabase().delete("samples", "device=?", new String[]{otherDevice});
        }
    }

    @Test
    public void tappingSensorCardOpensItsHistoryAndCloseReturnsToTracker() {
        try (ActivityScenario<DeviceTrackerActivity> scenario = openMoistureTracker()) {
            success(65.5, 120);
            onView(allOf(withId(R.id.sensorCard), hasDescendant(withText("Moisture"))))
                    .perform(scrollTo(), click());
            onView(withText("Humidity history")).check(matches(isDisplayed()));
            onView(withText("Raw readings")).check(matches(isChecked()));
            onView(withText("1-minute rolling average")).check(matches(isChecked()));
            onView(withText("Close")).perform(click());
            awaitMoisture(R.id.tvSensorValue, "65.5 %");
        }
    }

    @Test
    public void trackerShowsFirstFailureWithoutDefaultZeroReadings() {
        try (ActivityScenario<DeviceTrackerActivity> scenario = openMoistureTracker()) {
            onMain(() -> MonitoringState.publish(sensorDevice, false));
            awaitMoisture(R.id.tvSensorValue, "Unavailable");
            awaitMoisture(R.id.tvSensorAverage, "Unavailable");
            awaitMoisture(R.id.tvStatusLabel, "Connection lost — readings outdated");
            onView(moistureField(R.id.tvStatusLabel)).check((view, error) -> {
                if (error != null) throw error;
                assertEquals(Color.RED, ((TextView) view).getCurrentTextColor());
            });
        }
    }

    @Test
    public void trackerKeepsStaleReadingsThenClearsWarningOnRecovery() {
        try (ActivityScenario<DeviceTrackerActivity> scenario = openMoistureTracker()) {
            success(65.5, 120);
            onMain(() -> MonitoringState.publish(sensorDevice, false));
            awaitMoisture(R.id.tvSensorValue, "65.5 %");
            awaitMoisture(R.id.tvStatusLabel, "Connection lost — readings outdated");
            success(42.0, 80);
            awaitMoisture(R.id.tvSensorValue, "42.0 %");
            awaitMoisture(R.id.tvSensorAverage, "53.8 %");
            awaitMoisture(R.id.tvStatusLabel, "Connected");
            scenario.recreate();
            awaitMoisture(R.id.tvSensorValue, "42.0 %");
        }
    }

    @Test
    public void dashboardShowsFailureAndRecoveryWithoutChangingTrackingPreference()
    {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class))
        {
            SharedPreferences prefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);


            assertTrue(prefs.edit().putBoolean("Device 1_added", true)
                    .putBoolean("Device 1_track_moisture", true).commit());


            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);


            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);


            success(65.5, 120);
            onMain(() -> MonitoringState.publish(sensorDevice, false));
            onView(withId(R.id.tvTrackingMain)).check(matches(withText("Tracking: Moisture")));
            onView(withId(R.id.tvConnectionStatusMain)).check(matches(
                    withText("Connection lost — readings outdated")));
            success(42.0, 80);
            onView(withId(R.id.tvConnectionStatusMain)).check(matches(withText("Connected")));
        }
    }

    @Test
    public void humidityScenariosUpdateMoistureTracker() {
        try (ActivityScenario<DeviceTrackerActivity> scenario = openMoistureTracker()) {
            for (HumidityScenarios.Scenario profile : HumidityScenarios.Scenario.values()) {
                for (int seconds = 0; seconds <= profile.endSeconds();
                        seconds += HumidityScenarios.INTERVAL_SECONDS) {
                    double humidity = profile.humidityAt(seconds);
                    success(humidity, 120);
                    if (Double.isNaN(humidity)) continue;
                    awaitMoisture(R.id.tvSensorValue, humidity + " %");
                    awaitMoisture(R.id.tvStatusLabel, "Connected");
                }
            }
        }
    }

    @Test
    public void foodStatusTracksChangesAndDoesNotReuseReadingsForAnotherDevice() {
        DatabaseHelper database = DatabaseHelper.getInstance(context);
        long first = database.insertGroceryItem(new GroceryItem("UI-4 first item", true,
                "", "", "Other", 1, "pcs", "", "Device 1"));
        long second = database.insertGroceryItem(new GroceryItem("UI-4 second item", true,
                "", "", "Other", 1, "pcs", "", "Device 2"));
        try {
            assertTrue(first > 0);
            assertTrue(second > 0);
            try (ActivityScenario<DeviceTrackerActivity> scenario = openMoistureTracker()) {
                assertFoodStatus("UI-4 first item", "Reading unavailable");
                success(65.0, 120);
                assertFoodStatus("UI-4 first item", "Normal");
                success(65.0, 1100);
                assertFoodStatus("UI-4 first item", "Check Food");
                success(65.0, -1);
                assertFoodStatus("UI-4 first item", "Reading unavailable");
                success(65.0, 120);
                onMain(() -> MonitoringState.publish(sensorDevice, false));
                assertFoodStatus("UI-4 first item", "Reading unavailable");
                success(65.0, 120);
                assertFoodStatus("UI-4 first item", "Normal");
            }
            Intent secondTracker = new Intent(context, DeviceTrackerActivity.class)
                    .putExtra("device_name", "Device 2")
                    .putExtra("track_moisture", true);
            try (ActivityScenario<DeviceTrackerActivity> scenario = ActivityScenario.launch(secondTracker)) {
                assertFoodStatus("UI-4 second item", "Reading unavailable");
                success(65.0, 1100);
                assertFoodStatus("UI-4 second item", "Reading unavailable");
            }
        } finally {
            database.deleteGroceryItem(first);
            database.deleteGroceryItem(second);
        }
    }

    private void assertFoodStatus(String item, String status) {
        onView(allOf(withId(R.id.tvTrackedItemFoodStatus), hasSibling(withText(item))))
                .check(matches(withText(status)));
    }

    @Test
    public void missingSensorReadingWarnsOnlyForSelectedMeasurement() {
        try (ActivityScenario<DeviceTrackerActivity> scenario = openMoistureTracker()) {
            success(Double.NaN, 120);
            awaitMoisture(R.id.tvSensorValue, "Unavailable");
            awaitMoisture(R.id.tvStatusLabel, "Sensor reading unavailable");
            // Missing TVOC must not mark a valid moisture reading as disconnected.
            success(42.0, -1);
            awaitMoisture(R.id.tvStatusLabel, "Connected");
        }
    }
}
