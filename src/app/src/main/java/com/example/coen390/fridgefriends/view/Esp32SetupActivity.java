package com.example.coen390.fridgefriends.view;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.espressif.provisioning.DeviceConnectionEvent;
import com.espressif.provisioning.ESPConstants;
import com.espressif.provisioning.ESPDevice;
import com.espressif.provisioning.listeners.ProvisionListener;
import com.example.coen390.fridgefriends.R;
import com.example.coen390.fridgefriends.network.Esp32Discovery;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Esp32SetupActivity extends AppCompatActivity {
    private static final String EXTRA_ADD_TRACKING = "add_tracking";
    private static final int SETUP_PERMISSIONS = 1;
    private static final String LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";
    private static final ParcelUuid SERVICE_UUID =
            ParcelUuid.fromString("021a9004-0382-4aea-bff4-6b3f1c5adfb4");

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, ScanResult> discovered = new LinkedHashMap<>();
    private final Runnable scanFinished = this::showDevices;
    private final Runnable sessionTimedOut = () -> finishAttempt(R.string.esp32_setup_timeout);

    private BluetoothLeScanner scanner;
    private ESPDevice device;
    private ScanResult selected;
    private Button findButton;
    private Button connectButton;
    private Button scanCodeButton;
    private Button useSavedButton;
    private EditText ssid;
    private EditText password;
    private EditText setupCode;
    private TextView status;
    private boolean sendingCredentials;

    // ==============================
    // SETUP CODE SCANNING
    // ==============================
    private final ActivityResultLauncher<ScanOptions> qrScanner =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() == null) return;
                String code = result.getContents().trim();
                if (code.matches("[0-9a-fA-F]{16}")) {
                    setupCode.setText(code.toUpperCase(Locale.ROOT));
                    setupCode.setError(null);
                } else {
                    setupCode.setError(getString(R.string.esp32_invalid_qr));
                    setupCode.requestFocus();
                }
            });

    static Intent forAddingDevice(Context context) {
        return new Intent(context, Esp32SetupActivity.class).putExtra(EXTRA_ADD_TRACKING, true);
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            String name = advertisedName(result);
            if (scanner != null && name != null && name.startsWith("PROV_FF_")) {
                discovered.put(name, result);
            }
        }

        @Override
        public void onScanFailed(int errorCode) {
            stopScan();
            status.setText(R.string.esp32_scan_failed);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_esp32_setup);
        View root = findViewById(R.id.esp32SetupRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        findButton = findViewById(R.id.esp32Find);
        connectButton = findViewById(R.id.esp32Connect);
        scanCodeButton = findViewById(R.id.esp32ScanCode);
        useSavedButton = findViewById(R.id.esp32UseSaved);
        ssid = findViewById(R.id.esp32Ssid);
        password = findViewById(R.id.esp32Password);
        setupCode = findViewById(R.id.esp32Code);
        status = findViewById(R.id.esp32Status);
        findViewById(R.id.esp32Back).setOnClickListener(v -> finish());
        findButton.setOnClickListener(v -> findWithPermissions());
        connectButton.setOnClickListener(v -> connect());
        scanCodeButton.setOnClickListener(v -> qrScanner.launch(new ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(getString(R.string.esp32_scan_code_prompt))
                .setBeepEnabled(false)
                .setOrientationLocked(false)));
        String savedDevice = Esp32Discovery.selectedDevice(this);
        if (savedDevice != null) {
            status.setText(getString(R.string.esp32_saved_device, savedDevice));
            if (getIntent().getBooleanExtra(EXTRA_ADD_TRACKING, false)) {
                findViewById(R.id.esp32PairedDivider).setVisibility(View.VISIBLE);
                useSavedButton.setVisibility(View.VISIBLE);
                useSavedButton.setOnClickListener(v -> openTrackingSetup());
            }
        }
        EventBus.getDefault().register(this);
    }

    // ==============================
    // BLUETOOTH DISCOVERY
    // ==============================
    private void findWithPermissions() {
        List<String> required = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            required.add(Manifest.permission.BLUETOOTH_SCAN);
            required.add(Manifest.permission.BLUETOOTH_CONNECT);
        } else {
            required.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 37) {
            required.add(LOCAL_NETWORK);
        }
        required.removeIf(permission -> checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED);
        if (required.isEmpty()) {
            startScan();
        } else {
            requestPermissions(required.toArray(new String[0]), SETUP_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != SETUP_PERMISSIONS || results.length == 0) return;
        for (int result : results) {
            if (result != PackageManager.PERMISSION_GRANTED) {
                status.setText(R.string.esp32_permissions_denied);
                return;
            }
        }
        startScan();
    }

    private void startScan() {
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !adapter.isEnabled() || adapter.getBluetoothLeScanner() == null) {
            status.setText(R.string.esp32_enable_bluetooth);
            return;
        }

        selected = null;
        discovered.clear();
        connectButton.setEnabled(false);
        findButton.setEnabled(false);
        scanCodeButton.setEnabled(false);
        useSavedButton.setEnabled(false);
        status.setText(R.string.esp32_scanning);
        scanner = adapter.getBluetoothLeScanner();
        ScanFilter filter = new ScanFilter.Builder().setServiceUuid(SERVICE_UUID).build();
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
        scanner.startScan(Collections.singletonList(filter), settings, scanCallback);
        handler.postDelayed(scanFinished, 5_000);
    }

    private void stopScan() {
        handler.removeCallbacks(scanFinished);
        if (scanner != null) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                // TODO: Consider calling
                //    ActivityCompat#requestPermissions
                // here to request the missing permissions, and then overriding
                //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
                //                                          int[] grantResults)
                // to handle the case where the user grants the permission. See the documentation
                // for ActivityCompat#requestPermissions for more details.
                return;
            }
            scanner.stopScan(scanCallback);
            scanner = null;
        }
        findButton.setEnabled(true);
        scanCodeButton.setEnabled(true);
        useSavedButton.setEnabled(true);
    }

    private static String advertisedName(ScanResult result) {
        return result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
    }

    private void showDevices() {
        stopScan();
        if (discovered.isEmpty()) {
            status.setText(R.string.esp32_no_devices);
            return;
        }
        String[] names = discovered.keySet().toArray(new String[0]);
        status.setText(R.string.esp32_select_device);
        new AlertDialog.Builder(this)
                .setTitle(R.string.esp32_select_device)
                .setItems(names, (dialog, which) -> {
                    selected = discovered.get(names[which]);
                    status.setText(getString(R.string.esp32_selected_device, names[which]));
                    connectButton.setEnabled(true);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ==============================
    // WI-FI PROVISIONING
    // ==============================
    private void connect() {
        if (selected == null || device != null) return;
        String network = ssid.getText().toString();
        if (network.trim().isEmpty() || network.getBytes(StandardCharsets.UTF_8).length > 32) {
            ssid.setError(getString(R.string.esp32_invalid_ssid));
            return;
        }
        if (setupCode.getText().toString().trim().isEmpty()) {
            setupCode.setError(getString(R.string.esp32_enter_code));
            return;
        }

        device = new ESPDevice(getApplicationContext(), ESPConstants.TransportType.TRANSPORT_BLE,
                ESPConstants.SecurityType.SECURITY_1);
        device.setProofOfPossession(setupCode.getText().toString().trim());
        setConnecting(true);
        status.setText(R.string.esp32_connecting);
        handler.postDelayed(sessionTimedOut, 60_000);
        device.connectBLEDevice(selected.getDevice(), SERVICE_UUID.toString());
    }

    @Subscribe(threadMode = ThreadMode.MAIN_ORDERED)
    public void onEsp32Connection(DeviceConnectionEvent event) {
        if (device == null) return;
        if (event.getEventType() == ESPConstants.EVENT_DEVICE_CONNECTED && !sendingCredentials) {
            sendingCredentials = true;
            provision();
        } else if (event.getEventType() != ESPConstants.EVENT_DEVICE_CONNECTED) {
            finishAttempt(R.string.esp32_connection_lost);
        }
    }

    private void provision() {
        ESPDevice attempt = device;
        String name = advertisedName(selected);
        status.setText(R.string.esp32_joining_wifi);
        attempt.provision(ssid.getText().toString(), password.getText().toString(), new ProvisionListener() {
            @Override public void wifiConfigSent() {}
            @Override public void wifiConfigApplied() {}
            @Override public void createSessionFailed(Exception e) { fail(R.string.esp32_setup_code_failed); }
            @Override public void wifiConfigFailed(Exception e) { fail(R.string.esp32_provision_failed); }
            @Override public void wifiConfigApplyFailed(Exception e) { fail(R.string.esp32_provision_failed); }
            @Override public void onProvisioningFailed(Exception e) { fail(R.string.esp32_provision_failed); }

            @Override
            public void provisioningFailedFromDevice(ESPConstants.ProvisionFailureReason reason) {
                if (reason == ESPConstants.ProvisionFailureReason.AUTH_FAILED) {
                    fail(R.string.esp32_wifi_auth_failed);
                } else if (reason == ESPConstants.ProvisionFailureReason.NETWORK_NOT_FOUND) {
                    fail(R.string.esp32_wifi_not_found);
                } else {
                    fail(R.string.esp32_provision_failed);
                }
            }

            @Override
            public void deviceProvisioningSuccess() {
                handler.post(() -> {
                    if (device != attempt) return;
                    Esp32Discovery.selectDevice(Esp32SetupActivity.this, name);
                    selected = null;
                    password.setText("");
                    setupCode.setText("");
                    finishAttempt(R.string.esp32_setup_succeeded);
                    if (getIntent().getBooleanExtra(EXTRA_ADD_TRACKING, false)) {
                        openTrackingSetup();
                    }
                });
            }

            private void fail(int message) {
                handler.post(() -> {
                    if (device == attempt) finishAttempt(message);
                });
            }
        });
    }

    private void setConnecting(boolean busy) {
        findButton.setEnabled(!busy);
        scanCodeButton.setEnabled(!busy);
        useSavedButton.setEnabled(!busy);
        connectButton.setEnabled(!busy && selected != null);
        ssid.setEnabled(!busy);
        password.setEnabled(!busy);
        setupCode.setEnabled(!busy);
    }

    private void openTrackingSetup() {
        startActivity(new Intent(this, AddDeviceActivity.class));
        finish();
    }

    // ==============================
    // CONNECTION CLEANUP
    // ==============================
    private void disconnect() {
        handler.removeCallbacks(sessionTimedOut);
        ESPDevice previous = device;
        device = null;
        sendingCredentials = false;
        if (previous != null) previous.disconnectDevice();
    }

    private void finishAttempt(int message) {
        disconnect();
        setConnecting(false);
        status.setText(message);
    }

    @Override
    protected void onDestroy() {
        EventBus.getDefault().unregister(this);
        stopScan();
        disconnect();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
