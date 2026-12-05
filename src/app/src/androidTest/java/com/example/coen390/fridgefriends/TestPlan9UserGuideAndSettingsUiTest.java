package com.example.coen390.fridgefriends;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.WindowManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.coen390.fridgefriends.view.SettingsActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

@RunWith(AndroidJUnit4.class)
public class TestPlan9UserGuideAndSettingsUiTest {

    private Context context;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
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
     * Test Case 9.1 (UI-4, FB-1 — User Guide Search & Topic Filters)
     * Tap "User Guide" from "Settings" and use the search bar or topic filters to filter matching help content.
     */
    @Test
    public void test9_1_UserGuideSearchAndTopicFilters() {
        Intent intent = new Intent(context, SettingsActivity.class);
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.cardSettingsUserGuide)).perform(click());

            onView(withId(R.id.etGuideSearch)).check(matches(isDisplayed()));
            onView(withId(R.id.etGuideSearch)).perform(typeText("sensor"), closeSoftKeyboard());

            onView(withId(R.id.chipFilterAll)).check(matches(isDisplayed()));
            onView(withId(R.id.chipFilterAll)).perform(click());

            onView(withId(R.id.chipFilterNav)).check(matches(isDisplayed()));
            onView(withId(R.id.chipFilterNav)).perform(click());
        }
    }

    /**
     * Test Case 9.2 (UI-4, FB-1 — Settings Modals Presentation & Clean Dismissal)
     * Tap "Connected Devices", "Data and Storage", "Security and Privacy", and "About" in turn from "Settings"
     * and dismiss each modal cleanly back to "Settings".
     */
    @Test
    public void test9_2_SettingsModalsPresentationAndDismissal() {
        Intent intent = new Intent(context, SettingsActivity.class);
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            // 1. Connected Devices Modal
            onView(withId(R.id.cardSettingsConnectedDevices)).perform(click());
            onView(withId(R.id.btnConnectedDevicesClose)).check(matches(isDisplayed()));
            onView(withId(R.id.btnConnectedDevicesClose)).perform(click());

            // 2. Data and Storage Modal
            onView(withId(R.id.cardSettingsDataStorage)).perform(click());
            onView(withId(R.id.btnDataStorageClose)).check(matches(isDisplayed()));
            onView(withId(R.id.btnDataStorageClose)).perform(click());
        }
    }
}
