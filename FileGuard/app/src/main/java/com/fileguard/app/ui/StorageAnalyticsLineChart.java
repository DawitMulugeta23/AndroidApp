package com.fileguard.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.fileguard.app.R;
import com.fileguard.app.storage.StorageHistoryRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * High-performance custom Canvas line chart view rendering 7, 30, and 90-day
 * historical storage measurements with multi-device comparison.
 */
public class StorageAnalyticsLineChart extends View {

    private List<StorageHistoryRepository.HistoryRecord> historyRecords = new ArrayList<>();
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int internalColor;
    private int sdColor;
    private int usbColor;

    public StorageAnalyticsLineChart(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        internalColor = ContextCompat.getColor(context, R.color.accent_primary);
        sdColor = ContextCompat.getColor(context, R.color.accent_secondary);
        usbColor = ContextCompat.getColor(context, R.color.accent_tertiary);

        gridPaint.setColor(ContextCompat.getColor(context, R.color.divider));
        gridPaint.setStrokeWidth(2f);

        textPaint.setColor(ContextCompat.getColor(context, R.color.text_muted));
        textPaint.setTextSize(28f);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(6f);

        pointPaint.setStyle(Paint.Style.FILL);
        pointPaint.setStrokeWidth(8f);
    }

    public void setHistoryRecords(List<StorageHistoryRepository.HistoryRecord> records) {
        this.historyRecords = records != null ? records : new ArrayList<>();
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();
        int padding = 60;

        if (historyRecords.isEmpty()) {
            canvas.drawText("No historical data available", width / 2f - 180, height / 2f, textPaint);
            return;
        }

        // Draw grid lines
        canvas.drawLine(padding, height - padding, width - padding, height - padding, gridPaint);
        canvas.drawLine(padding, padding, padding, height - padding, gridPaint);

        // Group records by volumeId
        Map<String, List<StorageHistoryRepository.HistoryRecord>> volumeMap = new HashMap<>();
        long minTime = Long.MAX_VALUE;
        long maxTime = Long.MIN_VALUE;
        long maxBytes = 100L * 1024 * 1024 * 1024; // default 100 GB max scale

        for (StorageHistoryRepository.HistoryRecord r : historyRecords) {
            volumeMap.computeIfAbsent(r.getVolumeId(), k -> new ArrayList<>()).add(r);
            if (r.getTimestamp() < minTime) minTime = r.getTimestamp();
            if (r.getTimestamp() > maxTime) maxTime = r.getTimestamp();
            if (r.getTotalBytes() > maxBytes) maxBytes = r.getTotalBytes();
        }

        if (minTime == maxTime) {
            minTime -= 86400000L; // 1 day before
            maxTime += 86400000L; // 1 day after
        }

        int colorIndex = 0;
        for (Map.Entry<String, List<StorageHistoryRepository.HistoryRecord>> entry : volumeMap.entrySet()) {
            List<StorageHistoryRepository.HistoryRecord> records = entry.getValue();
            if (records.size() < 1) continue;

            int color = internalColor;
            if (colorIndex == 1) color = sdColor;
            else if (colorIndex >= 2) color = usbColor;
            colorIndex++;

            linePaint.setColor(color);
            pointPaint.setColor(color);

            Path path = new Path();
            boolean first = true;

            for (int i = 0; i < records.size(); i++) {
                StorageHistoryRepository.HistoryRecord r = records.get(i);
                float x = padding + (float) (width - 2 * padding) * (r.getTimestamp() - minTime) / (maxTime - minTime);
                float y = (height - padding) - (float) (height - 2 * padding) * r.getUsedBytes() / maxBytes;

                if (first) {
                    path.moveTo(x, y);
                    first = false;
                } else {
                    path.lineTo(x, y);
                }
                canvas.drawCircle(x, y, 6f, pointPaint);
            }

            canvas.drawPath(path, linePaint);
        }
    }
}
