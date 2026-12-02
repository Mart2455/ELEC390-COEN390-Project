package com.example.coen390.fridgefriends.network;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;

import java.net.InetAddress;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class Esp32Discovery {
    private static final String SERVICE_TYPE = "_fridgefriends._tcp.";
    private static final String DEVICE_NAME = "device_name";

    private Esp32Discovery() {}

    // ==============================
    // PAIRED DEVICE STORAGE
    // ==============================
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("Esp32Connection", Context.MODE_PRIVATE);
    }

    public static String selectedDevice(Context context) {
        return prefs(context).getString(DEVICE_NAME, null);
    }

    /** Older fridge profiles used the shared pairing until a profile was bound. */
    public static String deviceForFridge(Context context, String fridge) {
        return prefs(context).getString("fridge:" + fridge, selectedDevice(context));
    }

    public static void bindFridge(Context context, String fridge, boolean newProfile) {
        String key = "fridge:" + fridge;
        if (newProfile || !prefs(context).contains(key)) {
            prefs(context).edit().putString(key, selectedDevice(context)).apply();
        }
    }

    public static void selectDevice(Context context, String name) {
        SharedPreferences pairing = prefs(context);
        String previous = selectedDevice(context);
        SharedPreferences.Editor editor = pairing.edit();
        if (previous != null && !previous.equals(name)) {
            SharedPreferences profiles = context.getSharedPreferences("DevicePrefs", Context.MODE_PRIVATE);
            for (String fridge : new String[]{"Device 1", "Device 2", "Device 3"}) {
                String key = "fridge:" + fridge;
                if (profiles.getBoolean(fridge + "_added", false) && !pairing.contains(key)) {
                    editor.putString(key, previous);
                }
            }
        }
        editor.putString(DEVICE_NAME, name).apply();
    }

    // ==============================
    // LOCAL NETWORK DISCOVERY
    // ==============================
    // Call on a worker thread. Discovery is stopped after resolution or timeout.
    @SuppressWarnings("deprecation")
    static URL find(Context context, String name) throws Exception {
        NsdManager nsd = context.getSystemService(NsdManager.class);
        WifiManager wifi = context.getApplicationContext().getSystemService(WifiManager.class);
        WifiManager.MulticastLock multicast = wifi.createMulticastLock("FridgeFriends discovery");
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<NsdServiceInfo> resolved = new AtomicReference<>();
        AtomicBoolean resolving = new AtomicBoolean();
        AtomicBoolean closed = new AtomicBoolean();

        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String type) {}
            @Override public void onDiscoveryStopped(String type) {}
            @Override public void onServiceLost(NsdServiceInfo service) {}
            @Override public void onStartDiscoveryFailed(String type, int error) { finished.countDown(); }
            @Override public void onStopDiscoveryFailed(String type, int error) {}

            @Override
            public void onServiceFound(NsdServiceInfo service) {
                if (closed.get() || !name.equals(service.getServiceName())
                        || !resolving.compareAndSet(false, true)) {
                    return;
                }
                nsd.resolveService(service, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo info, int error) {
                        finished.countDown();
                    }
                    @Override public void onServiceResolved(NsdServiceInfo info) {
                        resolved.set(info);
                        finished.countDown();
                    }
                });
            }
        };

        boolean started = false;
        multicast.acquire();
        try {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener);
            started = true;
            if (!finished.await(8, TimeUnit.SECONDS)) {
                return null;
            }
            NsdServiceInfo info = resolved.get();
            InetAddress address = info == null ? null : info.getHost();
            return address == null ? null : new URL("http", address.getHostAddress(), info.getPort(), "/sensors");
        } finally {
            closed.set(true);
            try {
                if (started) {
                    nsd.stopServiceDiscovery(listener);
                }
            } catch (IllegalArgumentException ignored) {
                // Android already removed the listener after a start failure.
            } finally {
                multicast.release();
            }
        }
    }
}
