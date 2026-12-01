package com.example.coen390.fridgefriends.controller;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.example.coen390.fridgefriends.alert.Sensor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** One row per ESP32 response. A missing or invalid value is stored as SQL NULL. */
public final class SensorHistory extends SQLiteOpenHelper {
    public static final long WINDOW_MS = 60_000;
    public static final Sensor[] DASHBOARD_SENSORS = {
            Sensor.TEMPERATURE, Sensor.HUMIDITY, Sensor.TVOC, Sensor.ECO2, Sensor.ALCOHOL
    };
    private static SensorHistory instance;

    public static synchronized SensorHistory get(Context context) {
        if (instance == null) instance = new SensorHistory(context.getApplicationContext());
        return instance;
    }

    private SensorHistory(Context context) {
        super(context, "sensor_history.db", null, 1);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE samples (id INTEGER PRIMARY KEY, device TEXT NOT NULL,"
                + " time_ms INTEGER NOT NULL, temperature REAL, humidity REAL, tvoc REAL,"
                + " eco2 REAL, alcohol REAL, gas_resistance REAL, pressure REAL)");
        db.execSQL("CREATE INDEX samples_device_time ON samples(device, time_ms)");
        for (Sensor sensor : DASHBOARD_SENSORS) {
            String column = column(sensor);
            db.execSQL("CREATE INDEX samples_latest_" + column + " ON samples(device,time_ms)"
                    + " WHERE " + column + " IS NOT NULL");
        }
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing sensor history migration");
    }

    private static String column(Sensor sensor) {
        switch (sensor) {
            case TEMPERATURE: return "temperature";
            case HUMIDITY: return "humidity";
            case TVOC: return "tvoc";
            case ECO2: return "eco2";
            case ALCOHOL: return "alcohol";
            case GAS_RESISTANCE: return "gas_resistance";
        }
        throw new IllegalArgumentException(sensor.name());
    }

    public void record(String device, long time, double temperature, double humidity,
                       double tvoc, double eco2, double alcohol, double gasResistance, double pressure) {
        ContentValues values = new ContentValues();
        values.put("device", device);
        values.put("time_ms", time);
        put(values, Sensor.TEMPERATURE, temperature);
        put(values, Sensor.HUMIDITY, humidity);
        put(values, Sensor.TVOC, tvoc);
        put(values, Sensor.ECO2, eco2);
        put(values, Sensor.ALCOHOL, alcohol);
        put(values, Sensor.GAS_RESISTANCE, gasResistance);
        if (Double.isFinite(pressure) && pressure > 0) values.put("pressure", pressure);
        getWritableDatabase().insertOrThrow("samples", null, values);
    }

    private static void put(ContentValues values, Sensor sensor, double value) {
        if (sensor.isValid(value)) values.put(column(sensor), value);
    }

    public static final class Summary {
        public double latest = Double.NaN;
        public double average = Double.NaN;
    }

    public Summary summarize(String device, Sensor sensor, long now) {
        Summary result = new Summary();
        if (device == null) return result;
        SQLiteDatabase db = getReadableDatabase();
        String column = column(sensor);
        try (Cursor cursor = db.rawQuery("SELECT " + column + " FROM samples"
                + " WHERE device=? AND " + column + " IS NOT NULL ORDER BY time_ms DESC,id DESC LIMIT 1",
                new String[]{device})) {
            if (cursor.moveToFirst()) result.latest = cursor.getDouble(0);
        }
        try (Cursor cursor = db.rawQuery("SELECT AVG(" + column + ") FROM samples"
                + " WHERE device=? AND time_ms>? AND time_ms<=?",
                new String[]{device, Long.toString(now - WINDOW_MS), Long.toString(now)})) {
            if (cursor.moveToFirst() && !cursor.isNull(0)) result.average = cursor.getDouble(0);
        }
        return result;
    }

    public static final class Point {
        public final long time;
        public final double raw;
        public final double average;

        Point(long time, double raw, double average) {
            this.time = time;
            this.raw = raw;
            this.average = average;
        }
    }

    /** Read one sensor in time order with a one-minute warm-up before the visible range. */
    public List<Point> read(String device, Sensor sensor, long start, long end) {
        List<Point> points = new ArrayList<>();
        if (device == null) return points;
        String column = column(sensor);
        ArrayDeque<Point> window = new ArrayDeque<>();
        double sum = 0;
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT time_ms," + column + " FROM samples WHERE device=?"
                        + " AND time_ms>=? AND time_ms<=? ORDER BY time_ms,id",
                new String[]{device, Long.toString(start - WINDOW_MS), Long.toString(end)})) {
            while (!Thread.currentThread().isInterrupted() && cursor.moveToNext()) {
                long time = cursor.getLong(0);
                while (!window.isEmpty() && window.peekFirst().time <= time - WINDOW_MS) {
                    sum -= window.removeFirst().raw;
                }
                if (window.isEmpty()) sum = 0;
                double raw = cursor.isNull(1) ? Double.NaN : cursor.getDouble(1);
                if (Double.isFinite(raw)) sum += raw;
                double average = Double.isFinite(raw) ? sum / (window.size() + 1)
                        : window.isEmpty() ? Double.NaN : sum / window.size();
                Point point = new Point(time, raw, average);
                if (Double.isFinite(raw)) window.addLast(point);
                if (time >= start) points.add(point);
            }
        }
        return points;
    }
}
