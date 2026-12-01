package com.example.coen390.fridgefriends.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import com.example.coen390.fridgefriends.controller.SensorHistory.Point;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class SensorHistoryChart extends View {
    static final int RAW_COLOR = Color.rgb(47, 102, 62);
    static final int AVERAGE_COLOR = Color.rgb(108, 75, 152);
    private static final long GAP_MS = 15_000;
    private static final long MIN_ZOOM_MS = 30_000;

    interface PointListener { void onSelected(Point point); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector gestures;
    private final ScaleGestureDetector scale;
    private final PointListener listener;
    private final String unit;
    private final float density;
    private List<Point> points = Collections.emptyList();
    private boolean rawVisible = true;
    private boolean averageVisible = true;
    private boolean autoFit = true;
    private long fittedSpan;
    private long rangeStart, rangeEnd, viewStart, viewEnd;
    private Point selected;

    SensorHistoryChart(Context context, String unit, PointListener listener) {
        super(context);
        this.unit = unit;
        this.listener = listener;
        density = getResources().getDisplayMetrics().density;
        paint.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
        setContentDescription("Sensor history chart. Tap to inspect a reading. Pinch to zoom.");
        setFocusable(true);
        scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                long span = viewEnd - viewStart;
                long newSpan = Math.max(MIN_ZOOM_MS, Math.round(span / (double) detector.getScaleFactor()));
                float fraction = Math.max(0, Math.min(1, (detector.getFocusX() - left()) / plotWidth()));
                autoFit = newSpan >= fittedSpan;
                if (autoFit) fitTimeAxis();
                else setViewport(viewStart + Math.round((double) fraction * (span - newSpan)), newSpan);
                return true;
            }
        });
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }

            @Override public boolean onSingleTapUp(MotionEvent event) {
                performClick();
                selectAt(event.getX());
                return true;
            }

            @Override public boolean onScroll(MotionEvent down, MotionEvent move, float dx, float dy) {
                if (Math.abs(move.getX() - down.getX()) < Math.abs(move.getY() - down.getY())
                        || scale.isInProgress() || move.getPointerCount() > 1
                        || autoFit) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                long span = viewEnd - viewStart;
                setViewport(viewStart + Math.round((double) dx * span / plotWidth()), span);
                return true;
            }
        });
    }

    void setSeries(boolean raw, boolean average) {
        rawVisible = raw;
        averageVisible = average;
        if (selected != null && !isPlottable(selected)) selected = null;
        if (autoFit) fitTimeAxis();
        listener.onSelected(selected);
        invalidate();
    }

    boolean isRawVisible() { return rawVisible; }
    boolean isAverageVisible() { return averageVisible; }

    void setData(List<Point> points, long start, long end, boolean reset) {
        long span = viewEnd - viewStart;
        boolean followLatest = autoFit || viewEnd == rangeEnd;
        this.points = points;
        rangeStart = start;
        rangeEnd = end;
        if (reset) {
            selected = null;
            autoFit = true;
        }
        if (autoFit || span <= 0) fitTimeAxis();
        else setViewport(followLatest ? end - span : viewStart, span);
        if (selected != null && selected.time < start) selected = null;
        listener.onSelected(selected);
    }

    private void fitTimeAxis() {
        int first = 0;
        int last = points.size() - 1;
        while (first <= last && !isPlottable(points.get(first))) first++;
        while (last > first && !isPlottable(points.get(last))) last--;
        if (first > last) {
            fittedSpan = rangeEnd - rangeStart;
            setViewport(rangeStart, fittedSpan);
            return;
        }
        long firstTime = points.get(first).time;
        long lastTime = points.get(last).time;
        long padding = Math.max(2_500, (lastTime - firstTime) / 25);
        fittedSpan = Math.min(rangeEnd - rangeStart,
                Math.max(2 * MIN_ZOOM_MS, lastTime - firstTime + 2 * padding));
        setViewport(firstTime + (lastTime - firstTime - fittedSpan) / 2, fittedSpan);
    }

    private void setViewport(long start, long span) {
        span = Math.min(span, rangeEnd - rangeStart);
        viewStart = Math.max(rangeStart, Math.min(start, rangeEnd - span));
        viewEnd = viewStart + span;
        invalidate();
    }

    static int lowerBound(List<Point> points, long time) {
        int low = 0;
        int high = points.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (points.get(mid).time < time) low = mid + 1;
            else high = mid;
        }
        return low;
    }

    private boolean isPlottable(Point point) {
        return (rawVisible && Double.isFinite(point.raw))
                || (averageVisible && Double.isFinite(point.average));
    }

    private void selectAt(float x) {
        if (x < left() || x > right()) return;
        long time = viewStart + Math.round((double) (x - left()) / plotWidth() * (viewEnd - viewStart));
        int next = lowerBound(points, time);
        int previous = next - 1;
        while (previous >= 0 && !isPlottable(points.get(previous))
                && points.get(previous).time >= viewStart) previous--;
        while (next < points.size() && !isPlottable(points.get(next))
                && points.get(next).time <= viewEnd) next++;
        Point before = previous >= 0 && points.get(previous).time >= viewStart ? points.get(previous) : null;
        Point after = next < points.size() && points.get(next).time <= viewEnd ? points.get(next) : null;
        selected = after == null || (before != null && time - before.time <= after.time - time) ? before : after;
        listener.onSelected(selected);
        invalidate();
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getPointerCount() > 1) getParent().requestDisallowInterceptTouchEvent(true);
        scale.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (viewEnd <= viewStart) return;
        int start = lowerBound(points, viewStart);
        int end = lowerBound(points, viewEnd + 1);
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int i = start; i < end; i++) {
            Point point = points.get(i);
            if (rawVisible && Double.isFinite(point.raw)) {
                min = Math.min(min, point.raw);
                max = Math.max(max, point.raw);
            }
            if (averageVisible && Double.isFinite(point.average)) {
                min = Math.min(min, point.average);
                max = Math.max(max, point.average);
            }
        }
        if (!Double.isFinite(min)) {
            drawText(canvas, rawVisible || averageVisible ? "No readings in this range" : "Select a series to display",
                    getWidth() / 2f, getHeight() / 2f, Paint.Align.CENTER);
            return;
        }
        double padding = min == max ? Math.max(0.1, Math.abs(min) * 0.02) : (max - min) * 0.08;
        double step = tickStep(Math.max(0.000001, (max - min + 2 * padding) / 4));
        min = Math.floor((min - padding) / step) * step;
        max = Math.ceil((max + padding) / step) * step;
        drawAxes(canvas, min, max, step);
        canvas.save();
        canvas.clipRect(left(), top() - 2 * density, right() + 2 * density, bottom() + 2 * density);
        if (rawVisible) drawSeries(canvas, start, end, min, max, true);
        if (averageVisible) drawSeries(canvas, start, end, min, max, false);
        if (selected != null && selected.time >= viewStart && selected.time <= viewEnd) {
            float x = xFor(selected.time);
            paint.setColor(Color.DKGRAY);
            paint.setStrokeWidth(density);
            canvas.drawLine(x, top(), x, bottom(), paint);
            if (rawVisible && Double.isFinite(selected.raw)) {
                paint.setColor(RAW_COLOR);
                canvas.drawCircle(x, yFor(selected.raw, min, max), 4 * density, paint);
            }
            if (averageVisible && Double.isFinite(selected.average)) {
                paint.setColor(AVERAGE_COLOR);
                canvas.drawCircle(x, yFor(selected.average, min, max), 4 * density, paint);
            }
        }
        canvas.restore();
    }

    private static double tickStep(double target) {
        double magnitude = Math.pow(10, Math.floor(Math.log10(target)));
        double normalized = target / magnitude;
        if (normalized <= 1) return magnitude;
        if (normalized <= 2) return 2 * magnitude;
        if (normalized <= 5) return 5 * magnitude;
        return 10 * magnitude;
    }

    private void drawAxes(Canvas canvas, double min, double max, double step) {
        NumberFormat numbers = NumberFormat.getNumberInstance();
        numbers.setMaximumFractionDigits(Math.max(0, (int) Math.ceil(-Math.log10(step))));
        drawText(canvas, unit, left(), 13 * density, Paint.Align.LEFT);
        int ticks = (int) Math.round((max - min) / step);
        for (int i = 0; i <= ticks; i++) {
            double value = min + step * i;
            if (Math.abs(value) < step / 2) value = 0;
            float y = yFor(value, min, max);
            paint.setColor(Color.LTGRAY);
            paint.setStrokeWidth(1);
            canvas.drawLine(left(), y, right(), y, paint);
            drawText(canvas, numbers.format(value), left() - 4 * density, y + 3 * density, Paint.Align.RIGHT);
        }
        DateFormat format = new SimpleDateFormat(viewEnd - viewStart > 86_400_000
                ? "MMM d HH:mm" : viewEnd - viewStart <= 60_000 ? "HH:mm:ss" : "HH:mm", Locale.getDefault());
        drawText(canvas, format.format(new Date(viewStart)), left(), bottom() + 16 * density, Paint.Align.LEFT);
        drawText(canvas, format.format(new Date(viewEnd)), right(), bottom() + 16 * density, Paint.Align.RIGHT);
        drawText(canvas, "Time", (left() + right()) / 2, bottom() + 32 * density, Paint.Align.CENTER);
    }

    /** Use each pixel column's extrema so short spikes remain visible at wide time scales. */
    private void drawSeries(Canvas canvas, int start, int end, double min, double max, boolean raw) {
        paint.setColor(raw ? RAW_COLOR : AVERAGE_COLOR);
        paint.setStrokeWidth(1.5f * density);
        long lastTime = Long.MIN_VALUE;
        int column = Integer.MIN_VALUE;
        float low = 0, high = 0, lastY = 0;
        for (int i = start; i < end; i++) {
            Point point = points.get(i);
            double value = raw ? point.raw : point.average;
            int x = Math.round(xFor(point.time));
            boolean valid = Double.isFinite(value);
            boolean hasPrevious = column != Integer.MIN_VALUE;
            boolean connected = valid && hasPrevious && point.time - lastTime <= GAP_MS;
            if (!connected || x != column) {
                if (hasPrevious) drawColumn(canvas, column, low, high);
                if (!valid) {
                    column = Integer.MIN_VALUE;
                    continue;
                }
                float y = yFor(value, min, max);
                if (connected) canvas.drawLine(column, lastY, x, y, paint);
                column = x;
                low = high = y;
            }
            lastY = yFor(value, min, max);
            low = Math.min(low, lastY);
            high = Math.max(high, lastY);
            lastTime = point.time;
        }
        if (column != Integer.MIN_VALUE) drawColumn(canvas, column, low, high);
    }

    private void drawColumn(Canvas canvas, int x, float low, float high) {
        if (low == high) canvas.drawCircle(x, low, density, paint);
        else canvas.drawLine(x, low, x, high, paint);
    }

    private void drawText(Canvas canvas, String text, float x, float y, Paint.Align align) {
        paint.setColor(Color.DKGRAY);
        paint.setTextAlign(align);
        canvas.drawText(text, x, y, paint);
    }

    private float left() { return 49 * density; }
    private float right() { return getWidth() - 8 * density; }
    private float top() { return 25 * density; }
    private float bottom() { return getHeight() - 40 * density; }
    private float plotWidth() { return Math.max(1, right() - left()); }
    private float xFor(long time) { return left() + (float) (time - viewStart) / (viewEnd - viewStart) * plotWidth(); }
    private float yFor(double value, double min, double max) {
        return bottom() - (float) ((value - min) / (max - min)) * (bottom() - top());
    }
}