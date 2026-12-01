package com.example.coen390.fridgefriends.view;

import android.content.Context;
import android.database.SQLException;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.res.ResourcesCompat;

import com.example.coen390.fridgefriends.R;

import com.example.coen390.fridgefriends.MonitoringState;
import com.example.coen390.fridgefriends.alert.Sensor;
import com.example.coen390.fridgefriends.network.Esp32Discovery;
import com.example.coen390.fridgefriends.controller.SensorHistory;
import com.example.coen390.fridgefriends.controller.SensorHistory.Point;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class SensorHistoryDialog {
    private static final String[] RANGE_LABELS = {"Last hour", "Last 24 hours", "Last 7 days", "Last 30 days"};
    private static final long HOUR_MS = 3_600_000;
    private static final long[] RANGES = {HOUR_MS, 24 * HOUR_MS, 7 * 24 * HOUR_MS, 30 * 24 * HOUR_MS};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<Point> points = new ArrayList<>();
    private final SensorHistory history;
    private final Sensor sensor;
    private final String device;
    private final SensorHistoryChart chart;
    private final TextView status;
    private final TextView detail;
    private final Spinner range;
    private final MonitoringState.Listener observer = this::onPoll;
    private boolean closed;
    private boolean loading;
    private int loadedRange = -1;
    private long loadedThrough;
    private MonitoringState.Snapshot connection;

    private final AlertDialog dialog;

    static AlertDialog show(Context context, String device, Sensor sensor, Runnable onDismiss) {
        return new SensorHistoryDialog(context, device, sensor, onDismiss).dialog;
    }

    private SensorHistoryDialog(Context context, String device, Sensor sensor, Runnable onDismiss) {
        this.device = device;
        this.sensor = sensor;
        history = SensorHistory.get(context);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(context, 24);
        content.setPadding(padding, padding, padding, dp(context, 16));
        Typeface font = ResourcesCompat.getFont(context, R.font.quicksand);
        TextView title = new TextView(context);
        title.setText(sensor.getSensorName() + " history");
        title.setTextSize(22);
        title.setTextColor(Color.rgb(51, 51, 51));
        title.setTypeface(font, Typeface.BOLD);
        content.addView(title);

        status = new TextView(context);
        status.setTypeface(font);
        status.setTextColor(Color.DKGRAY);
        status.setPadding(0, dp(context, 8), 0, 0);
        content.addView(status);

        range = new Spinner(context);
        range.setContentDescription("History time range");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, RANGE_LABELS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        range.setAdapter(adapter);
        content.addView(range, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48)));

        CheckBox raw = new CheckBox(context);
        raw.setText("Raw readings");
        raw.setTypeface(font);
        raw.setTextColor(SensorHistoryChart.RAW_COLOR);
        raw.setChecked(true);
        content.addView(raw);
        CheckBox average = new CheckBox(context);
        average.setText("1-minute rolling average");
        average.setTypeface(font);
        average.setTextColor(SensorHistoryChart.AVERAGE_COLOR);
        average.setChecked(true);
        content.addView(average);

        detail = new TextView(context);
        detail.setTypeface(font);
        detail.setTextColor(Color.DKGRAY);
        chart = new SensorHistoryChart(context, sensor.getUnit(), this::showPoint);
        content.addView(chart, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 230)));
        content.addView(detail);
        showPoint(null);
        raw.setOnCheckedChangeListener((button, checked) -> chart.setSeries(checked, average.isChecked()));
        average.setOnCheckedChangeListener((button, checked) -> chart.setSeries(raw.isChecked(), checked));

        range.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view,
                                                  int position, long id) {
                refresh();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        TextView close = new TextView(context);
        close.setText("Close");
        close.setTextColor(context.getColor(R.color.dark_green));
        close.setTextSize(16);
        close.setTypeface(font, Typeface.BOLD);
        close.setMinHeight(dp(context, 48));
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(context, 16), 0, dp(context, 16), 0);
        android.util.TypedValue ripple = new android.util.TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        close.setBackgroundResource(ripple.resourceId);
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeParams.gravity = Gravity.END;
        content.addView(close, closeParams);

        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundResource(R.drawable.bg_dialog_rounded);
        scroll.setClipToOutline(true);
        scroll.addView(content);
        dialog = new AlertDialog.Builder(context)
                .setView(scroll)
                .create();
        dialog.setOnDismissListener(ignored -> {
            closed = true;
            MonitoringState.removeObserver(observer);
            handler.removeCallbacksAndMessages(null);
            worker.shutdownNow();
            onDismiss.run();
        });
        close.setOnClickListener(view -> dialog.dismiss());
        close.setFocusable(true);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        MonitoringState.observe(observer);
        handler.postDelayed(tick, MonitoringState.POLL_INTERVAL_MS);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, MonitoringState.POLL_INTERVAL_MS);
        }
    };

    private void onPoll(MonitoringState.Snapshot state) {
        connection = state;
        refresh();
    }

    private void refresh() {
        if (closed) return;
        updateStatus();
        if (loading) return;
        int position = Math.max(0, range.getSelectedItemPosition());
        long end = System.currentTimeMillis();
        long start = end - RANGES[position];
        boolean reset = loadedRange != position || end < loadedThrough;
        // Overlap the previous boundary to include a concurrent insert with the same timestamp.
        long from = reset ? start : Math.max(start, loadedThrough - 1000);
        loading = true;
        worker.execute(() -> {
            try {
                List<Point> update = history.read(device, sensor, from, end);
                handler.post(() -> {
                    if (closed) return;
                    loading = false;
                    if (position != range.getSelectedItemPosition()) {
                        refresh();
                        return;
                    }
                    if (reset) points.clear();
                    points.subList(SensorHistoryChart.lowerBound(points, from), points.size()).clear();
                    points.subList(0, SensorHistoryChart.lowerBound(points, start)).clear();
                    points.addAll(update);
                    loadedRange = position;
                    loadedThrough = end;
                    chart.setData(points, start, end, reset);
                    updateStatus();
                });
            } catch (SQLException error) {
                Log.e("SensorHistory", "Unable to load chart", error);
                handler.post(() -> {
                    if (closed) return;
                    loading = false;
                    status.setText("Unable to load sensor history");
                });
            }
        });
    }

    private void updateStatus() {
        if (device == null) {
            status.setText("No ESP32 paired");
            return;
        }
        boolean live = device.equals(Esp32Discovery.selectedDevice(status.getContext()))
                && connection != null && device.equals(connection.deviceId) && connection.connected
                && android.os.SystemClock.elapsedRealtime() - connection.receivedAtElapsedMs
                < com.example.coen390.fridgefriends.alert.AlertConfig.MAX_READING_AGE_MS;
        status.setText(live ? device : device + " · Live readings unavailable or outdated");
    }

    private void showPoint(Point point) {
        if (point == null) {
            detail.setText("Tap a reading for details. Pinch to zoom and drag to move through time.");
            return;
        }
        String timestamp = new SimpleDateFormat("MMM d, yyyy HH:mm:ss.SSS z", Locale.getDefault())
                .format(new Date(point.time));
        StringBuilder text = new StringBuilder(timestamp);
        if (chart.isRawVisible()) text.append("\nRaw: ").append(format(point.raw));
        if (chart.isAverageVisible()) text.append("\nRolling average: ").append(format(point.average));
        detail.setText(text);
    }

    private String format(double value) {
        return Double.isFinite(value)
                ? BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() + " " + sensor.getUnit()
                : "Unavailable";
    }

    private static int dp(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }
}