package com.example.coen390.fridgefriends.view;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.content.SharedPreferences;
import android.content.Intent;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.List;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.graphics.Color;

import com.example.coen390.fridgefriends.SensorMonitoringService;
import com.example.coen390.fridgefriends.MonitoringState;
import com.example.coen390.fridgefriends.network.Esp32Discovery;
import com.example.coen390.fridgefriends.R;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import com.example.coen390.fridgefriends.alert.ReminderCheck;
import com.example.coen390.fridgefriends.alert.ReminderConfig;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    private MonitoringState.Snapshot monitoringState;
    private DeviceAdapter deviceAdapter;
    private final MonitoringState.Listener monitoringListener = state -> {

        TextView textTemperatureView = findViewById(R.id.tvTempMain);   // this holds the value of the Text view

        // Update the textview to have the temperature value
        // Need to first verify that the readings are actually happening



        monitoringState = state;

        // Np readings
        if(!state.hasReadings)
        {
            textTemperatureView.setText("--°C");
        }
        else
        {
            // Important to convert to a string!!!
            textTemperatureView.setText(String.format(java.util.Locale.getDefault(), "%.1f°C",state.temperature));
        }
        if (deviceAdapter != null)
            deviceAdapter.notifyDataSetChanged();
    };

    @Override
    protected void onStart()
    {
        super.onStart();
        MonitoringState.observe(monitoringListener);
    }

    @Override
    protected void onStop()
    {

        MonitoringState.removeObserver(monitoringListener);
        super.onStop();
    }


    //popup asking the user to allow notifs (Android 13+)
    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                //nothing to do: if refused, AlertNotifier just won't show alerts
            });

    //ask only on Android 13+ and only if not already allowed
    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    //runs the reminder check once a day at 9am
    private void scheduleReminderCheck() {
        //find the time until the next 9:00
        Calendar now = Calendar.getInstance();
        Calendar nextCheck = Calendar.getInstance();
        nextCheck.set(Calendar.HOUR_OF_DAY, ReminderConfig.CHECK_HOUR);
        nextCheck.set(Calendar.MINUTE, 0);
        nextCheck.set(Calendar.SECOND, 0);
        //if 9am already passed today, the check happens tmr
        if (nextCheck.before(now))
            nextCheck.add(Calendar.DAY_OF_MONTH, 1);
        long waitTime = nextCheck.getTimeInMillis() - now.getTimeInMillis();

        //repeat every day, first check wait until 9am
        PeriodicWorkRequest dailyCheck = new PeriodicWorkRequest.Builder(ReminderCheck.class, 1, TimeUnit.DAYS)
                .setInitialDelay(waitTime, TimeUnit.MILLISECONDS)
                .build();

        //only schedule the check once
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "reminder_check", ExistingPeriodicWorkPolicy.KEEP, dailyCheck);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        askNotificationPermission();
        scheduleReminderCheck();

        // Make the monitoring reset everytime the app is turned on

        SharedPreferences prefs = getSharedPreferences("DevicePrefs" , MODE_PRIVATE);

        String[] devices = {"Device 1", "Device 2" , "Device 3"}; // each device is created

        // loop through the devices, activate the service
        for (int i = 0; i < devices.length; i++)
        {
            // return false if this device not connected, meaning sensoring device not setup
            boolean added = prefs.getBoolean(devices[i] + "_added" , false);

            // next is to verify if the sensor is actually tracking something

            boolean trackingEnabled = prefs.getBoolean(devices[i] + "_track_moisture", false)
                                                        || prefs.getBoolean(devices[i] + "_track_freshness", false)
                                                        || prefs.getBoolean(devices[i] + "_track_fermentation", false);

            // If both are true the sensor is atleast tracking a single thing

            if (added && trackingEnabled)
            {
                // Basically abstract class of an operation to be performed
                // !!! CAN BE USED BY SERVICE CLASS !!!
                Intent serviceIntent = new Intent(this, SensorMonitoringService.class);
                ContextCompat.startForegroundService(this, serviceIntent);
                break;
            }
        }

        // Hide the default Action Bar to match your clean mockup
        if (getSupportActionBar() != null)
        {
            getSupportActionBar().hide();
        }

        // Link UI Elements
        // ==============================
        // ADD DEVICE POPUP
        // ==============================
        View addMenu = findViewById(R.id.overlayAddMenu);
        View addDevice = findViewById(R.id.btnAddDevice);
        findViewById(R.id.btnPlus).setOnClickListener(v -> {
            addMenu.setVisibility(View.VISIBLE);
            addDevice.startAnimation(android.view.animation.AnimationUtils.loadAnimation(this, R.anim.scale_up));
        });
        addMenu.setOnClickListener(v -> addMenu.setVisibility(View.GONE));
        findViewById(R.id.btnOverlayClose).setOnClickListener(v -> addMenu.setVisibility(View.GONE));
        addDevice.setOnClickListener(v -> {
            addMenu.setVisibility(View.GONE);
            startActivity(Esp32SetupActivity.forAddingDevice(this));
        });

        ImageButton navCart = findViewById(R.id.navCart);
        ImageButton navFridge = findViewById(R.id.navFridge);
        ImageButton navSettings = findViewById(R.id.navSettings);

        // Make the Fridge icon the active one by default when this page opens
        navFridge.setSelected(true);

        // Change colors when they click other icons
        navCart.setOnClickListener(v -> {
            startActivity(new Intent(MainActivity.this, GroceryListActivity.class));
            overridePendingTransition(0, 0);
        });

        navFridge.setOnClickListener(v -> {
            navFridge.setSelected(true);
            navCart.setSelected(false);
            navSettings.setSelected(false);
        });

        navSettings.setOnClickListener(v -> {
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            overridePendingTransition(0, 0);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadDevices();
    }

    private void loadDevices() {
        LinearLayout layoutEmptyState = findViewById(R.id.layoutEmptyState);
        LinearLayout layoutAddedDevices = findViewById(R.id.layoutAddedDevices);
        TextView tvTempMain = findViewById(R.id.tvTempMain);
        RecyclerView rvDevices = findViewById(R.id.rvDevices);

        SharedPreferences prefs = getSharedPreferences("DevicePrefs", MODE_PRIVATE);
        List<DeviceItem> items = new ArrayList<>();
        String[] possibleDevices = {"Device 1", "Device 2", "Device 3"};

        for (String dName : possibleDevices) {
            if (prefs.getBoolean(dName + "_added", false)) {
                DeviceItem item = new DeviceItem();
                item.name = dName;
                String iconName = prefs.getString(dName + "_icon_name", "");
                item.iconResId = FridgeSetupActivity.resolveIconResId(this, iconName, dName);
                
                boolean trackFresh = prefs.getBoolean(dName + "_track_freshness", false);
                boolean trackMoist = prefs.getBoolean(dName + "_track_moisture", false);
                boolean trackFerm = prefs.getBoolean(dName + "_track_fermentation", false);
                
                item.trackFreshness = trackFresh;
                item.trackMoisture = trackMoist;
                item.trackFermentation = trackFerm;

                StringBuilder sb = new StringBuilder();
                if (trackFresh) sb.append("Freshness");
                if (trackMoist) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append("Moisture");
                }
                if (trackFerm) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append("Fermentation");
                }

                if (sb.length() > 0) {
                    item.trackingText = sb.toString();
                    if (trackFresh) item.trackingColor = "#85B751";
                    else if (trackMoist) item.trackingColor = "#7EC8E3";
                    else item.trackingColor = "#9D84B7";
                } else {
                    item.trackingText = "None";
                    item.trackingColor = "#777777";
                }
                
                items.add(item);
            }
        }

        if (items.isEmpty()) {
            layoutEmptyState.setVisibility(View.VISIBLE);
            layoutAddedDevices.setVisibility(View.GONE);
            tvTempMain.setVisibility(View.GONE);
        } else {
            layoutEmptyState.setVisibility(View.GONE);
            layoutAddedDevices.setVisibility(View.VISIBLE);
            tvTempMain.setVisibility(View.VISIBLE);

            rvDevices.setLayoutManager(new GridLayoutManager(this, 2));
            deviceAdapter = new DeviceAdapter(items);
            rvDevices.setAdapter(deviceAdapter);
        }
    }

    class DeviceItem {
        String name;
        int iconResId;
        String trackingText;
        String trackingColor;
        boolean trackFreshness, trackMoisture, trackFermentation;
    }

    class DeviceAdapter extends RecyclerView.Adapter<DeviceAdapter.ViewHolder> {
        List<DeviceItem> items;
        DeviceAdapter(List<DeviceItem> items) { this.items = items; }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_main_device, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            DeviceItem item = items.get(position);
            holder.tvDeviceNameMain.setText(item.name);
            holder.ivDeviceIconMain.setImageResource(item.iconResId);

            SpannableStringBuilder ssb = new SpannableStringBuilder("Tracking: ");
            boolean hasAny = false;

            if (item.trackFreshness) {
                int start = ssb.length();
                ssb.append("Freshness");
                ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#85B751")), start, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                hasAny = true;
            }

            if (item.trackMoisture) {
                if (hasAny) {
                    int commaStart = ssb.length();
                    ssb.append(", ");
                    ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#888888")), commaStart, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                int start = ssb.length();
                ssb.append("Moisture");
                ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#7EC8E3")), start, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                hasAny = true;
            }

            if (item.trackFermentation) {
                if (hasAny) {
                    int commaStart = ssb.length();
                    ssb.append(", ");
                    ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#888888")), commaStart, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                int start = ssb.length();
                ssb.append("Fermentation");
                ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#9D84B7")), start, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                hasAny = true;
            }

            if (!hasAny) {
                int start = ssb.length();
                ssb.append("None");
                ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#777777")), start, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }

            holder.tvTrackingMain.setText(ssb);

            String status;
            boolean warning = false;
            String sensorDevice = Esp32Discovery.deviceForFridge(MainActivity.this, item.name);
            if (sensorDevice != null && !sensorDevice.equals(Esp32Discovery.selectedDevice(MainActivity.this)))
            {
                warning = true;
                status = "Device inactive — readings outdated";
            }
            else if (monitoringState == null || !monitoringState.attempted
                    || !java.util.Objects.equals(sensorDevice, monitoringState.deviceId))
            {
                status = "Connecting...";
            }
            else if (!monitoringState.connected)
            {
                warning = true;
                status = monitoringState.hasReadings
                        ? "Connection lost — readings outdated"
                        : "Unable to connect — no readings available";
            }
            else if ((item.trackMoisture && Double.isNaN(monitoringState.humidity))
                    || (item.trackFreshness && monitoringState.tvoc < 0)
                    || (item.trackFermentation
                        && (monitoringState.eco2 < 0 || monitoringState.mq3Raw < 0)))
            {
                warning = true;
                status = "Sensor reading unavailable";
            }
            else
            {
                status = "Connected";
            }
            holder.tvConnectionStatusMain.setText(status);
            holder.tvConnectionStatusMain.setTextColor(
                    warning ? Color.RED : Color.parseColor("#777777"));

            boolean hasExpiredOrSpoiled = com.example.coen390.fridgefriends.model.FoodStatus
                    .isDeviceExpiredOrSpoiled(MainActivity.this, item.name, monitoringState);
            if (holder.layoutWarningBarMain != null) {
                holder.layoutWarningBarMain.setVisibility(hasExpiredOrSpoiled ? View.VISIBLE : View.GONE);
            }

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, DeviceTrackerActivity.class);
                intent.putExtra("device_name", item.name);
                
                SharedPreferences prefs = getSharedPreferences("DevicePrefs", MODE_PRIVATE);
                intent.putExtra("selected_icon", prefs.getInt(item.name + "_icon", R.drawable.baseline_add_24));
                intent.putExtra("track_freshness", prefs.getBoolean(item.name + "_track_freshness", false));
                intent.putExtra("track_moisture", prefs.getBoolean(item.name + "_track_moisture", false));
                intent.putExtra("track_fermentation", prefs.getBoolean(item.name + "_track_fermentation", false));
                
                startActivity(intent);
            });
        }

        @Override
        public int getItemCount() { return items.size(); }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvDeviceNameMain, tvTrackingMain, tvConnectionStatusMain;
            ImageView ivDeviceIconMain;
            View layoutWarningBarMain;

            ViewHolder(View itemView) {
                super(itemView);
                tvDeviceNameMain = itemView.findViewById(R.id.tvDeviceNameMain);
                tvTrackingMain = itemView.findViewById(R.id.tvTrackingMain);
                tvConnectionStatusMain = itemView.findViewById(R.id.tvConnectionStatusMain);
                ivDeviceIconMain = itemView.findViewById(R.id.ivDeviceIconMain);
                layoutWarningBarMain = itemView.findViewById(R.id.layoutWarningBarMain);
            }
        }
    }
}
