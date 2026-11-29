package com.example.coen390.fridgefriends.view;

import android.content.Context;
import android.content.Intent;
import android.widget.FrameLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.coen390.fridgefriends.R;
import com.example.coen390.fridgefriends.model.GroceryItem;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class StorageEstimateUiTest {
    @Test
    public void trackedItemCardShowsEstimatesAndClearsRecycledValues() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, DeviceTrackerActivity.class)
                .putExtra("device_name", "Device 1");
        List<GroceryItem> items = Arrays.asList(
                item("Raw ground meat"), item("Whole raw chicken or turkey"),
                item("Hard-cooked eggs"), item("Meat & Seafood"));

        try (ActivityScenario<DeviceTrackerActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                DeviceTrackerActivity.TrackedItemsAdapter adapter = activity.new TrackedItemsAdapter(items);
                DeviceTrackerActivity.TrackedItemsAdapter.ViewHolder holder =
                        adapter.onCreateViewHolder(new FrameLayout(activity), 0);
                String[] expected = {
                        activity.getString(R.string.storage_estimate_range, 1, 2),
                        activity.getString(R.string.storage_estimate_range, 2, 3),
                        activity.getString(R.string.storage_estimate_days, 7),
                        "Estimate unavailable"
                };

                for (int position = 0; position < expected.length; position++) {
                    adapter.onBindViewHolder(holder, position);
                    assertEquals(expected[position], holder.tvEstimate.getText().toString());
                }
            });
        }
    }

    private static GroceryItem item(String category) {
        return new GroceryItem(category, true, "", "", category, 1, "pcs", "");
    }
}
