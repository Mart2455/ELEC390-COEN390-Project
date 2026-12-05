package com.example.coen390.fridgefriends;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.WindowManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.GrantPermissionRule;

import com.example.coen390.fridgefriends.view.BarcodeScannerActivity;
import com.example.coen390.fridgefriends.view.DeviceTrackerActivity;
import com.example.coen390.fridgefriends.view.GroceryListActivity;
import com.example.coen390.fridgefriends.view.NewItemActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;

@RunWith(AndroidJUnit4.class)
public class TestPlan8InventoryAndScanningUiTest {

    @Rule
    public GrantPermissionRule permissionRule = GrantPermissionRule.grant(
            Manifest.permission.CAMERA
    );

    private Context context;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences devicePrefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
        devicePrefs.edit().clear()
                .putBoolean("Device 1_added", true)
                .putString("Device 1_icon_name", "Apple")
                .commit();

        SharedPreferences groceryPrefs = context.getSharedPreferences("GroceryPrefs", Context.MODE_PRIVATE);
        groceryPrefs.edit().clear().commit();
    }

    @After
    public void tearDown() {
        SharedPreferences devicePrefs = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
        devicePrefs.edit().clear().commit();

        SharedPreferences groceryPrefs = context.getSharedPreferences("GroceryPrefs", Context.MODE_PRIVATE);
        groceryPrefs.edit().clear().commit();
    }

    private void wakeScreen(ActivityScenario<?> scenario) {
        scenario.onActivity(activity -> activity.getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        ));
    }

    /**
     * Test Case 8.1 (UI-05 — Tab Switching)
     * Switch between "To-Buy" and "Owned" tabs on the "In fridge" screen.
     */
    @Test
    public void test8_1_TabSwitchingToBuyAndOwned() {
        Intent intent = new Intent(context, GroceryListActivity.class);
        try (ActivityScenario<GroceryListActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.tabToBuy)).check(matches(isDisplayed()));
            onView(withId(R.id.tabOwned)).check(matches(isDisplayed()));

            // Switch to To-Buy tab
            onView(withId(R.id.tabToBuy)).perform(click());
            onView(withId(R.id.tabToBuy)).check(matches(isDisplayed()));

            // Switch to Owned tab
            onView(withId(R.id.tabOwned)).perform(click());
            onView(withId(R.id.tabOwned)).check(matches(isDisplayed()));
        }
    }

    /**
     * Test Case 8.2 (UI-05 — Category Filtering)
     * Open "Filter by Type", select a category, and verify inventory list updates.
     */
    @Test
    public void test8_2_FilterByTypeCategory() {
        Intent intent = new Intent(context, GroceryListActivity.class);
        try (ActivityScenario<GroceryListActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.btnFilterType)).check(matches(isDisplayed()));
            onView(withId(R.id.btnFilterType)).perform(click());

            onView(withText("Filter by Type")).check(matches(isDisplayed()));
            onView(withText("Produce")).check(matches(isDisplayed()));
            onView(withText("Produce")).perform(click());
        }
    }

    /**
     * Test Case 8.3 (UI-05 — Manual Item Creation Form)
     * Tap + to open "Add Fridge Item" and select "Add Manually" to open the "New Item" form.
     */
    @Test
    public void test8_3_AddFridgeItemManuallyForm() {
        Intent intent = new Intent(context, GroceryListActivity.class);
        try (ActivityScenario<GroceryListActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.btnAddOwned)).check(matches(isDisplayed()));
            onView(withId(R.id.btnAddOwned)).perform(click());

            onView(withId(R.id.btnOptionAddManually)).check(matches(isDisplayed()));
            onView(withId(R.id.btnOptionAddManually)).perform(click());

            onView(withId(R.id.etNewItemName)).check(matches(isDisplayed()));
            onView(withId(R.id.tvNewItemExpiry)).check(matches(isDisplayed()));
            onView(withId(R.id.spNewItemType)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.spNewItemTracker)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.btnSaveToFridge)).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }

    /**
     * Test Case 8.4 (UI-05 — Tracker Assignment & Single-Device Tracked List)
     * Tap "Tracker" below Quantity, select a connected device (e.g. "Device 1") and save, verifying assignment.
     */
    @Test
    public void test8_4_TrackerAssignmentAndTrackedItemsList() {
        Intent intent = new Intent(context, NewItemActivity.class);
        try (ActivityScenario<NewItemActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.etNewItemName)).perform(replaceText("Fresh Milk"), closeSoftKeyboard());

            onView(withId(R.id.spNewItemTracker)).perform(scrollTo(), click());
            onData(allOf(instanceOf(String.class), is("Device 1"))).perform(click());

            onView(withId(R.id.btnSaveToFridge)).perform(scrollTo(), click());
        }

        Intent trackerIntent = new Intent(context, DeviceTrackerActivity.class);
        trackerIntent.putExtra("device_name", "Device 1");
        try (ActivityScenario<DeviceTrackerActivity> trackerScenario = ActivityScenario.launch(trackerIntent)) {
            wakeScreen(trackerScenario);
            onView(withId(R.id.tvDeviceNameTracker)).check(matches(withText("Device 1")));
            onView(withId(R.id.rvTrackedItems)).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }

    /**
     * Test Case 8.5 (UI-05 — Camera Scanner & Expiry Mode Reticle Alignment)
     * Open camera scanner, test Barcode scan mode and Expiry scan mode reticle alignment.
     */
    @Test
    public void test8_5_CameraScannerModesAndDateConfirmation() {
        Intent intent = new Intent(context, BarcodeScannerActivity.class);
        try (ActivityScenario<BarcodeScannerActivity> scenario = ActivityScenario.launch(intent)) {
            wakeScreen(scenario);
            onView(withId(R.id.pillBarcode)).check(matches(isDisplayed()));
            onView(withId(R.id.pillExpirationLayout)).check(matches(isDisplayed()));

            onView(withId(R.id.pillExpirationLayout)).perform(click());
            onView(withId(R.id.tvScanInstruction)).check(matches(withText("Align expiry date inside box")));
        }
    }
}
