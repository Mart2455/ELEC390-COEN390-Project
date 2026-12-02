package com.example.coen390.fridgefriends.view;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.coen390.fridgefriends.MonitoringState;
import com.example.coen390.fridgefriends.R;
import com.example.coen390.fridgefriends.alert.AlertConfig;
import com.example.coen390.fridgefriends.alert.Sensor;
import com.example.coen390.fridgefriends.controller.SensorHistory;
import com.example.coen390.fridgefriends.network.Esp32Discovery;
import com.example.coen390.fridgefriends.controller.DatabaseHelper;
import com.example.coen390.fridgefriends.model.DateParser;
import com.example.coen390.fridgefriends.model.FoodStatus;
import com.example.coen390.fridgefriends.model.GroceryItem;
import com.example.coen390.fridgefriends.model.ProductImageResolver;
import com.example.coen390.fridgefriends.model.StorageEstimate;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DeviceTrackerActivity extends AppCompatActivity {

    private String mDeviceName = "Unknown Device";
    private int mCurrentIconResId = R.drawable.baseline_add_24;

    private LinearLayout mLayoutStatGrid;
    private RecyclerView mRvTrackedItems;
    private TextView mTvNoTrackedItems;
    private View mLayoutWarningBarTracker;
    private DatabaseHelper mDatabaseHelper;
    private TrackedItemsAdapter mTrackedItemsAdapter;

    private final List<GroceryItem> mAssignedItems = new ArrayList<>();
    private final List<StatCardHolder> mStatCardHolders = new ArrayList<>();

    private final ExecutorService historyWorker = Executors.newSingleThreadExecutor();
    private final Handler historyHandler = new Handler(Looper.getMainLooper());
    private MonitoringState.Snapshot connection;
    private boolean historyActive;
    private boolean summaryPending;
    private boolean summaryRerunRequested;
    private AlertDialog historyDialog;
    private final Runnable refreshHistory = new Runnable() {
        @Override public void run() {
            loadSensorSummaries();
            historyHandler.postDelayed(this, MonitoringState.POLL_INTERVAL_MS);
        }
    };
    private static final Object FOOD_STATUS_UPDATE = new Object();
    private MonitoringState.Snapshot mFoodReadings;
    private final Handler mFoodStatusHandler = new Handler(Looper.getMainLooper());
    private final Runnable mRefreshFoodStatus = this::refreshFoodStatus;
    private final MonitoringState.Listener mMonitoringListener = this::updateReadings;

    @Override
    protected void onStart() {
        super.onStart();
        historyActive = true;
        MonitoringState.observe(mMonitoringListener);
        historyHandler.postDelayed(refreshHistory, MonitoringState.POLL_INTERVAL_MS);
    }

    @Override
    protected void onStop() {
        historyActive = false;
        historyHandler.removeCallbacks(refreshHistory);
        MonitoringState.removeObserver(mMonitoringListener);
        mFoodStatusHandler.removeCallbacks(mRefreshFoodStatus);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAssignedItems();
    }

    @Override
    protected void onDestroy() {
        if (historyDialog != null) historyDialog.dismiss();
        historyWorker.shutdownNow();
        super.onDestroy();
    }

    private void updateWarningBar() {
        if (mLayoutWarningBarTracker == null) return;
        boolean hasExpiredOrSpoiled = com.example.coen390.fridgefriends.model.FoodStatus
                .isDeviceExpiredOrSpoiled(this, mDeviceName, connection);
        mLayoutWarningBarTracker.setVisibility(hasExpiredOrSpoiled ? View.VISIBLE : View.GONE);
    }

    private void updateReadings(MonitoringState.Snapshot state) {
        connection = state;
        updateWarningBar();
        String device = Esp32Discovery.deviceForFridge(this, mDeviceName);
        mFoodReadings = device != null && device.equals(state.deviceId) ? state : null;
        mFoodStatusHandler.removeCallbacks(mRefreshFoodStatus);
        refreshFoodStatus();
        long remaining = foodReadingTimeRemaining();
        if (remaining > 0) {
            mFoodStatusHandler.postDelayed(mRefreshFoodStatus, remaining);
        }
        loadSensorSummaries();
    }

    private void loadSensorSummaries() {
        if (!historyActive) return;
        if (summaryPending) {
            summaryRerunRequested = true;
            return;
        }
        summaryPending = true;
        summaryRerunRequested = false;
        String device = Esp32Discovery.deviceForFridge(this, mDeviceName);
        SensorHistory history = SensorHistory.get(this);
        historyWorker.execute(() -> {
            Map<Sensor, SensorHistory.Summary> summaries = new EnumMap<>(Sensor.class);
            long now = System.currentTimeMillis();
            try {
                for (Sensor sensor : SensorHistory.DASHBOARD_SENSORS) {
                    summaries.put(sensor, history.summarize(device, sensor, now));
                }
            } catch (android.database.SQLException error) {
                android.util.Log.e("SensorHistory", "Unable to load sensor summaries", error);
            }
            historyHandler.post(() -> {
                summaryPending = false;
                if (!historyActive) return;
                boolean deviceChanged = !Objects.equals(device, Esp32Discovery.deviceForFridge(this, mDeviceName));
                if (summaryRerunRequested || deviceChanged) {
                    loadSensorSummaries();
                    if (deviceChanged) return;
                }
                showSensorSummaries(device, summaries);
            });
        });
    }

    private void showSensorSummaries(String device, Map<Sensor, SensorHistory.Summary> summaries) {
        boolean selected = device != null && Objects.equals(device, Esp32Discovery.selectedDevice(this));
        boolean attempted = selected && connection != null && device.equals(connection.deviceId)
                && connection.attempted;
        boolean connected = attempted && connection.connected && foodReadingTimeRemaining() > 0;

        for (StatCardHolder holder : mStatCardHolders) {
            SensorHistory.Summary summary = summaries.get(holder.sensor);
            double latest = summary == null ? Double.NaN : summary.latest;
            double average = summary == null ? Double.NaN : summary.average;
            holder.tvValue.setText(formatReading(holder.sensor, latest));
            holder.tvAverage.setText(formatReading(holder.sensor, average));
            boolean valid = connected && holder.sensor.isValid(currentReading(holder.sensor));
            String status;
            if (device == null) status = "No ESP32 paired";
            else if (!selected) status = "Device inactive — readings outdated";
            else if (!attempted) status = Double.isFinite(latest) ? "Connecting… showing saved readings" : "Connecting…";
            else if (!connected) status = "Connection lost — readings outdated";
            else if (!valid) status = Double.isFinite(latest) ? "Sensor unavailable — last valid reading shown" : "Sensor reading unavailable";
            else status = "Connected";
            holder.tvStatus.setText(status);
            holder.tvStatus.setTextColor(valid ? Color.parseColor(holder.colorHex) : Color.RED);
        }

        SensorHistory.Summary temperature = summaries.get(Sensor.TEMPERATURE);
        TextView temperatureView = findViewById(R.id.tvTempIcon);
        temperatureView.setText(temperature == null || !Double.isFinite(temperature.latest)
                ? "--°C" : String.format(Locale.getDefault(), "%.1f°C", temperature.latest));
    }

    private double currentReading(Sensor sensor) {
        switch (sensor) {
            case TEMPERATURE: return connection.temperature;
            case HUMIDITY: return connection.humidity;
            case TVOC: return connection.tvoc;
            case ECO2: return connection.eco2;
            case ALCOHOL: return connection.mq3Raw;
            default: return Double.NaN;
        }
    }

    private static String formatReading(Sensor sensor, double value) {
        if (!Double.isFinite(value)) return "Unavailable";
        return String.format(Locale.getDefault(), "%.1f %s", value, sensor.getUnit());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_device_tracker);

        mDatabaseHelper = DatabaseHelper.getInstance(this);

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        ImageButton btnBack = findViewById(R.id.btnBackTracker);
        btnBack.setOnClickListener(v -> {
            Intent intent = new Intent(DeviceTrackerActivity.this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });

        ImageButton btnOptionsTracker = findViewById(R.id.btnOptionsTracker);
        RelativeLayout overlayOptionsMenuTracker = findViewById(R.id.overlayOptionsMenuTracker);
        Button btnEditDeviceTracker = findViewById(R.id.btnEditDeviceTracker);
        ImageButton btnOverlayCloseTracker = findViewById(R.id.btnOverlayCloseTracker);

        btnOptionsTracker.setOnClickListener(v -> {
            overlayOptionsMenuTracker.setVisibility(View.VISIBLE);
            Animation scaleUp = AnimationUtils.loadAnimation(DeviceTrackerActivity.this, R.anim.scale_up);
            btnEditDeviceTracker.startAnimation(scaleUp);
        });

        String intentDeviceName = getIntent() != null ? getIntent().getStringExtra("device_name") : null;
        final String finalDeviceName = (intentDeviceName != null) ? intentDeviceName : "Unknown Device";
        mDeviceName = finalDeviceName;

        btnEditDeviceTracker.setOnClickListener(v -> {
            overlayOptionsMenuTracker.setVisibility(View.GONE);
            Intent intent = new Intent(DeviceTrackerActivity.this, FridgeSetupActivity.class);
            intent.putExtra("device_name", finalDeviceName);
            startActivity(intent);
        });

        btnOverlayCloseTracker.setOnClickListener(v -> overlayOptionsMenuTracker.setVisibility(View.GONE));
        overlayOptionsMenuTracker.setOnClickListener(v -> overlayOptionsMenuTracker.setVisibility(View.GONE));

        ImageButton navFridgeTracker = findViewById(R.id.navFridgeTracker);
        if (navFridgeTracker != null) {
            navFridgeTracker.setSelected(true);
            navFridgeTracker.setOnClickListener(v -> {
                Intent intent = new Intent(DeviceTrackerActivity.this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                overridePendingTransition(0, 0);
            });
        }

        ImageButton navCartTracker = findViewById(R.id.navCartTracker);
        if (navCartTracker != null) {
            navCartTracker.setOnClickListener(v -> {
                Intent intent = new Intent(DeviceTrackerActivity.this, GroceryListActivity.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
            });
        }

        ImageButton navSettingsTracker = findViewById(R.id.navSettingsTracker);
        if (navSettingsTracker != null) {
            navSettingsTracker.setOnClickListener(v -> {
                Intent intent = new Intent(DeviceTrackerActivity.this, SettingsActivity.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
            });
        }

        // Read intent extras & device state
        String deviceName = finalDeviceName;
        boolean trackFreshness = false;
        boolean trackMoisture = false;
        boolean trackFermentation = false;

        SharedPreferences devicePrefs = getSharedPreferences("DevicePrefs", MODE_PRIVATE);
        String storedIconName = devicePrefs.getString(deviceName + "_icon_name", "");
        mCurrentIconResId = FridgeSetupActivity.resolveIconResId(this, storedIconName, deviceName);

        if (getIntent() != null) {
            trackFreshness = getIntent().getBooleanExtra("track_freshness", false);
            trackMoisture = getIntent().getBooleanExtra("track_moisture", false);
            trackFermentation = getIntent().getBooleanExtra("track_fermentation", false);
        }

        // Apply device name and icon
        TextView tvDeviceNameTracker = findViewById(R.id.tvDeviceNameTracker);
        if (tvDeviceNameTracker != null) tvDeviceNameTracker.setText(deviceName);

        ImageView ivSelectedIcon = findViewById(R.id.ivSelectedIcon);
        if (ivSelectedIcon != null) ivSelectedIcon.setImageResource(mCurrentIconResId);

        // Setup Stat Grid Container
        mLayoutWarningBarTracker = findViewById(R.id.layoutWarningBarTracker);
        updateWarningBar();
        mLayoutStatGrid = findViewById(R.id.layoutStatGrid);
        setupStatGrid(trackMoisture, trackFreshness, trackFermentation);

        // Setup Tracked Produce Items RecyclerView
        mRvTrackedItems = findViewById(R.id.rvTrackedItems);
        mTvNoTrackedItems = findViewById(R.id.tvNoTrackedItems);

        if (mRvTrackedItems != null) {
            mRvTrackedItems.setLayoutManager(new LinearLayoutManager(this));
            mTrackedItemsAdapter = new TrackedItemsAdapter(mAssignedItems);
            mRvTrackedItems.setAdapter(mTrackedItemsAdapter);
        }

        // Setup Scroll Listener to hide floating 3-dot options button near the bottom
        NestedScrollView nestedScrollViewTracker = findViewById(R.id.nestedScrollViewTracker);
        if (nestedScrollViewTracker != null && btnOptionsTracker != null) {
            nestedScrollViewTracker.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                int scrollRange = v.getChildAt(0).getMeasuredHeight() - v.getMeasuredHeight();

                // If scrolling down or approaching bottom, smoothly hide options button
                if (scrollY > oldScrollY + 8 || (scrollRange > 0 && scrollY >= scrollRange - 60)) {
                    if (btnOptionsTracker.getVisibility() == View.VISIBLE) {
                        btnOptionsTracker.animate()
                                .alpha(0f)
                                .scaleX(0.7f)
                                .scaleY(0.7f)
                                .setDuration(150)
                                .withEndAction(() -> btnOptionsTracker.setVisibility(View.GONE));
                    }
                } else if (scrollY < oldScrollY - 8) {
                    // Scrolling up towards top, reveal options button
                    if (btnOptionsTracker.getVisibility() != View.VISIBLE) {
                        btnOptionsTracker.setVisibility(View.VISIBLE);
                        btnOptionsTracker.animate()
                                .alpha(1f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(150);
                    }
                }
            });
        }

        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                Intent intent = new Intent(DeviceTrackerActivity.this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
            }
        });

        loadAssignedItems();
    }

    private void setupStatGrid(boolean trackMoisture, boolean trackFreshness, boolean trackFermentation) {
        if (mLayoutStatGrid == null) return;
        mLayoutStatGrid.removeAllViews();
        mStatCardHolders.clear();

        addSensorCard(Sensor.TEMPERATURE, "Temperature", "BME680", "#5286A0", R.drawable.moisture_icon);
        if (trackMoisture) {
            addSensorCard(Sensor.HUMIDITY, "Moisture", "Relative humidity", "#41778B", R.drawable.moisture_icon);
        }
        if (trackFreshness) {
            addSensorCard(Sensor.TVOC, "Freshness", "TVOC", "#507B30", R.drawable.veggie_icon);
        }
        if (trackFermentation) {
            addSensorCard(Sensor.ECO2, "eCO₂", "Fermentation", "#765E92", R.drawable.voc_icon);
            addSensorCard(Sensor.ALCOHOL, "Alcohol (MQ-3)", "Fermentation", "#765E92", R.drawable.voc_icon);
        }

        int gap = dpToPx(16);
        android.content.res.Configuration configuration = getResources().getConfiguration();
        // Allow room for both values and their labels at larger system font sizes.
        int columns = configuration.screenWidthDp >= 365 * Math.max(1f, configuration.fontScale) ? 2 : 1;
        for (int i = 0; i < mStatCardHolders.size(); i += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = i == 0 ? 0 : gap;
            mLayoutStatGrid.addView(row, rowParams);
            boolean pair = columns == 2 && i + 1 < mStatCardHolders.size();
            addCardToRow(row, mStatCardHolders.get(i).cardView, 0);
            if (pair) addCardToRow(row, mStatCardHolders.get(i + 1).cardView, gap);
        }
    }

    private void addCardToRow(LinearLayout row, View card, int startMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.setMarginStart(startMargin);
        row.addView(card, params);
    }

    private void addSensorCard(Sensor sensor, String title, String subtitle, String colorHex, int iconResId) {
        View cardView = LayoutInflater.from(this).inflate(R.layout.item_stat_card, mLayoutStatGrid, false);
        StatCardHolder holder = new StatCardHolder();
        holder.sensor = sensor;
        holder.cardView = cardView;
        holder.tvStatus = cardView.findViewById(R.id.tvStatusLabel);
        holder.tvValue = cardView.findViewById(R.id.tvSensorValue);
        holder.tvAverage = cardView.findViewById(R.id.tvSensorAverage);
        holder.colorHex = colorHex;

        int color = Color.parseColor(colorHex);
        TextView titleView = cardView.findViewById(R.id.tvTrackingTitle);
        TextView subtitleView = cardView.findViewById(R.id.tvTrackingSubtitle);
        ImageView icon = cardView.findViewById(R.id.ivTrackerIcon);
        titleView.setText(title);
        subtitleView.setText(subtitle);
        icon.setImageResource(iconResId);
        icon.setColorFilter(color);
        holder.tvStatus.setTextColor(color);
        cardView.setOnClickListener(v -> historyDialog = SensorHistoryDialog.show(this,
                Esp32Discovery.deviceForFridge(this, mDeviceName), sensor, () -> historyDialog = null));
        mStatCardHolders.add(holder);
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }

    private void loadAssignedItems() {
        if (mDatabaseHelper == null || mDeviceName == null) return;
        mDatabaseHelper.syncFromSharedPreferences();

        List<GroceryItem> items = mDatabaseHelper.getItemsByDevice(mDeviceName);
        mAssignedItems.clear();
        if (items != null) {
            mAssignedItems.addAll(items);
        }

        if (mAssignedItems.isEmpty()) {
            if (mRvTrackedItems != null) mRvTrackedItems.setVisibility(View.GONE);
            if (mTvNoTrackedItems != null) mTvNoTrackedItems.setVisibility(View.VISIBLE);
        } else {
            if (mRvTrackedItems != null) mRvTrackedItems.setVisibility(View.VISIBLE);
            if (mTvNoTrackedItems != null) mTvNoTrackedItems.setVisibility(View.GONE);
            if (mTrackedItemsAdapter != null) mTrackedItemsAdapter.notifyDataSetChanged();
        }
        updateWarningBar();
    }

    private void fetchImageToView(String urlStr, ImageView imageView) {
        if (urlStr == null || urlStr.trim().isEmpty() || imageView == null) {
            return;
        }
        new Thread(() -> {
            try {
                URL url = new URL(urlStr);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(4000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                InputStream is = conn.getInputStream();
                Bitmap bitmap = BitmapFactory.decodeStream(is);
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (bitmap != null) {
                        imageView.setImageBitmap(bitmap);
                    }
                });
            } catch (Exception ignored) {}
        }).start();
    }

    private long foodReadingTimeRemaining() {
        if (mFoodReadings == null || mFoodReadings.receivedAtElapsedMs < 0) {
            return 0;
        }
        return AlertConfig.MAX_READING_AGE_MS
                - (SystemClock.elapsedRealtime() - mFoodReadings.receivedAtElapsedMs);
    }

    private void refreshFoodStatus() {
        if (mTrackedItemsAdapter != null) {
            mTrackedItemsAdapter.notifyItemRangeChanged(
                    0, mTrackedItemsAdapter.getItemCount(), FOOD_STATUS_UPDATE);
        }
    }

    // --- STAT CARD HOLDER CLASS ---
    static class StatCardHolder {
        Sensor sensor;
        View cardView;
        TextView tvAverage;
        TextView tvStatus;
        TextView tvValue;
        String colorHex;
    }

    // --- TRACKED PRODUCE ITEMS RECYCLERVIEW ADAPTER ---
    class TrackedItemsAdapter extends RecyclerView.Adapter<TrackedItemsAdapter.ViewHolder> {
        private final List<GroceryItem> items;

        TrackedItemsAdapter(List<GroceryItem> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tracked_produce, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            GroceryItem item = items.get(position);
            bindFoodStatus(holder, item);
            holder.tvName.setText(item.getName());
            holder.tvQuantity.setText(item.getQuantity() + " " + (item.getUnit() == null ? "pcs" : item.getUnit()));

            boolean isExpired = com.example.coen390.fridgefriends.model.DateParser.isExpired(item.getExpiryDate());
            if (holder.vExpiredBarItem != null) {
                holder.vExpiredBarItem.setVisibility(isExpired ? View.VISIBLE : View.GONE);
            }

            if (item.getExpiryDate() != null && !item.getExpiryDate().trim().isEmpty() && !item.getExpiryDate().equalsIgnoreCase("no expiration")) {
                String formattedDate = DateParser.formatDisplayDate(item.getExpiryDate());
                if (isExpired) {
                    holder.tvExpiry.setText("EXPIRED (" + formattedDate + ")");
                    holder.tvExpiry.setTextColor(Color.RED);
                } else {
                    holder.tvExpiry.setText(formattedDate);
                    holder.tvExpiry.setTextColor(getColor(R.color.dark_green));
                }
                holder.tvExpiry.setVisibility(View.VISIBLE);
            } else {
                holder.tvExpiry.setText("No expiry set");
                holder.tvExpiry.setTextColor(getColor(R.color.dark_green));
                holder.tvExpiry.setVisibility(View.VISIBLE);
            }

            StorageEstimate estimate = StorageEstimate.forCategory(item.getCategory());
            if (estimate == null) {
                holder.tvEstimate.setText(R.string.storage_estimate_unavailable);
            } else if (estimate.getMinDays() == estimate.getMaxDays()) {
                holder.tvEstimate.setText(getString(R.string.storage_estimate_days, estimate.getMaxDays()));
            } else {
                holder.tvEstimate.setText(getString(R.string.storage_estimate_range,
                        estimate.getMinDays(), estimate.getMaxDays()));
            }

            String imageUrl = item.getImageUrl();
            if (imageUrl == null || imageUrl.trim().isEmpty()) {
                imageUrl = ProductImageResolver.resolveImageUrl(item.getName(), item.getCategory());
            }
            fetchImageToView(imageUrl, holder.imgPhoto);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position,
                                     @NonNull List<Object> payloads) {
            if (payloads.contains(FOOD_STATUS_UPDATE)) {
                bindFoodStatus(holder, items.get(position));
            } else {
                super.onBindViewHolder(holder, position, payloads);
            }
        }

        private void bindFoodStatus(ViewHolder holder, GroceryItem item) {
            FoodStatus status = FoodStatus.evaluate(mDeviceName, item.getDeviceId(),
                    foodReadingTimeRemaining() > 0,
                    mFoodReadings == null ? Double.NaN : mFoodReadings.temperature,
                    mFoodReadings == null ? -1 : mFoodReadings.tvoc,
                    DateParser.getDaysUntilExpiry(item.getExpiryDate()));
            switch (status) {
                case NORMAL:
                    holder.tvFoodStatus.setText(R.string.food_status_normal);
                    holder.tvFoodStatus.setTextColor(getColor(R.color.food_status_normal));
                    break;
                case CHECK_FOOD:
                    holder.tvFoodStatus.setText(R.string.food_status_check);
                    holder.tvFoodStatus.setTextColor(getColor(R.color.food_status_check));
                    break;
                default:
                    holder.tvFoodStatus.setText(R.string.food_status_unavailable);
                    holder.tvFoodStatus.setTextColor(getColor(R.color.medium_grey));
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvName, tvQuantity, tvExpiry, tvEstimate, tvFoodStatus;
            ImageView imgPhoto;
            View vExpiredBarItem;

            ViewHolder(View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tvTrackedItemName);
                tvQuantity = itemView.findViewById(R.id.tvTrackedItemQuantity);
                tvExpiry = itemView.findViewById(R.id.tvTrackedItemExpiry);
                tvEstimate = itemView.findViewById(R.id.tvTrackedItemStorageEstimate);
                tvFoodStatus = itemView.findViewById(R.id.tvTrackedItemFoodStatus);
                imgPhoto = itemView.findViewById(R.id.imgTrackedItemPhoto);
                vExpiredBarItem = itemView.findViewById(R.id.vExpiredBarItem);
            }
        }
    }
}