package ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import proyectoarc_servidor.Servidor;

public class LatencyGraphIp extends ModulePanel {

    private static final int DEFAULT_SAMPLE_PERIOD_MS = 1000;
    private static final int DEFAULT_MAX_SAMPLES = 120;

    private static final int AXIS_PAD_LEFT = 48;
    private static final int AXIS_PAD_BOTTOM = 24;
    private static final int AXIS_PAD_TOP = 18;
    private static final int AXIS_PAD_RIGHT = 12;

    private final Servidor servidor;
    private final int samplePeriodMs;
    private final int maxSamples;

    private final Map<String, Deque<Float>> history;
    private final Map<String, Float> latestValues;

    public LatencyGraphIp(Servidor servidor) {
        this(servidor, DEFAULT_SAMPLE_PERIOD_MS, DEFAULT_MAX_SAMPLES);
    }

    public LatencyGraphIp(
            Servidor servidor,
            int samplePeriodMs,
            int maxSamples) {

        super("LATENCY.GRAPH.IP");

        if (samplePeriodMs <= 0) {
            throw new IllegalArgumentException("samplePeriodMs debe ser > 0");
        }

        if (maxSamples < 2) {
            throw new IllegalArgumentException("maxSamples debe ser >= 2");
        }

        this.servidor = servidor;
        this.samplePeriodMs = samplePeriodMs;
        this.maxSamples = maxSamples;

        this.history = new LinkedHashMap<>();
        this.latestValues = new LinkedHashMap<>();

        recordSample();
    }

    private LatencyGraphIp(
            Servidor servidor,
            int samplePeriodMs,
            int maxSamples,
            Map<String, Deque<Float>> initialHistory,
            Map<String, Float> initialValues) {

        super("LATENCY.BY.IP");

        this.servidor = servidor;
        this.samplePeriodMs = samplePeriodMs;
        this.maxSamples = maxSamples;

        this.history = new LinkedHashMap<>();
        this.latestValues = new LinkedHashMap<>();

        if (initialHistory != null) {
            for (Map.Entry<String, Deque<Float>> entry : initialHistory.entrySet()) {
                this.history.put(
                    entry.getKey(),
                    new ArrayDeque<>(entry.getValue())
                );
            }
        }

        if (initialValues != null) {
            this.latestValues.putAll(initialValues);
        }
    }

    public int getSamplePeriodMs() {
        return samplePeriodMs;
    }

    public int getMaxSamples() {
        return maxSamples;
    }

    public synchronized void recordSample() {

        if (servidor == null) {
            return;
        }

        Map<String, Float> current = servidor.getLatenciaMediaPorIP();

        // Eliminar IPs desconectadas
        history.keySet().retainAll(current.keySet());
        latestValues.keySet().retainAll(current.keySet());

        for (Map.Entry<String, Float> entry : current.entrySet()) {

            String ip = entry.getKey();
            float latency = entry.getValue();

            if (!Float.isFinite(latency) || latency < 0) {
                continue;
            }

            Deque<Float> samples = history.computeIfAbsent(
                ip,
                k -> new ArrayDeque<>(maxSamples)
            );

            if (samples.size() >= maxSamples) {
                samples.pollFirst();
            }

            samples.addLast(latency);
            latestValues.put(ip, latency);
        }
    }

    private float[] computeVerticalBounds(List<Float> allSamples) {

        if (allSamples.isEmpty()) {
            return new float[]{0.0f, 10.0f};
        }

        float min = Float.MAX_VALUE;
        float max = Float.MIN_VALUE;

        for (float value : allSamples) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }

        float span = max - min;

        if (span < 2.0f) {
            float center = (min + max) / 2.0f;
            float low = Math.max(0.0f, center - 1.0f);

            return new float[]{low, low + 2.0f};
        }

        float padding = span * 0.15f;

        return new float[]{
            Math.max(0.0f, min - padding),
            max + padding
        };
    }

    private String formatElapsedSeconds(double secondsAgo) {

        if (Math.abs(secondsAgo) < 0.05) {
            return "0s";
        }

        if (Math.abs(secondsAgo) < 10.0
                && Math.abs((secondsAgo * 10.0) % 10.0) > 0.05) {

            return String.format(Locale.US, "%.1fs", -secondsAgo);
        }

        return String.format(Locale.US, "%.0fs", -secondsAgo);
    }

    @Override
    protected ModulePanel copyState() {

        synchronized (this) {
            Map<String, Deque<Float>> copiedHistory = new LinkedHashMap<>();

            for (Map.Entry<String, Deque<Float>> entry : history.entrySet()) {
                copiedHistory.put(
                    entry.getKey(),
                    new ArrayDeque<>(entry.getValue())
                );
            }

            return new LatencyGraphIp(
                servidor,
                samplePeriodMs,
                maxSamples,
                copiedHistory,
                new LinkedHashMap<>(latestValues)
            );
        }
    }

    @Override
    protected void paintComponent(Graphics g) {

        super.paintComponent(g);

        Rectangle content = getContentBounds();

        if (content.width <= 8 || content.height <= 8) {
            return;
        }

        Map<String, List<Float>> snapshot = new LinkedHashMap<>();
        Map<String, Float> currentValues;

        synchronized (this) {
            for (Map.Entry<String, Deque<Float>> entry : history.entrySet()) {
                snapshot.put(
                    entry.getKey(),
                    new ArrayList<>(entry.getValue())
                );
            }

            currentValues = new LinkedHashMap<>(latestValues);
        }

        Graphics2D g2 = (Graphics2D) g.create();

        try {

            g2.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
            );

            g2.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON
            );

            g2.setFont(Palette.FONT_BODY);

            FontMetrics fm = g2.getFontMetrics();

            int lineH = fm.getHeight() + 3;

            int plotX = content.x + AXIS_PAD_LEFT;
            int plotY = content.y + AXIS_PAD_TOP;

            int plotW = Math.max(
                0,
                content.width - AXIS_PAD_LEFT - AXIS_PAD_RIGHT
            );

            int plotH = Math.max(
                0,
                content.height - AXIS_PAD_TOP - AXIS_PAD_BOTTOM
            );

            if (plotW <= 4 || plotH <= 4) {
                return;
            }

            // --------------------------------
            // LEYENDA
            // --------------------------------
            if (currentValues.isEmpty()) {
                g2.setColor(Palette.SECONDARY_COLOR);
                g2.drawString(
                    "NO ACTIVE IPS",
                    content.x,
                    content.y + fm.getAscent()
                );
            }

            // --------------------------------
            // ESCALA VERTICAL
            // --------------------------------

            List<Float> allSamples = new ArrayList<>();

            for (List<Float> samples : snapshot.values()) {
                allSamples.addAll(samples);
            }

            float[] bounds = computeVerticalBounds(allSamples);

            float minVal = bounds[0];
            float maxVal = bounds[1];

            float valueSpan = Math.max(0.0001f, maxVal - minVal);

            int gridLines = 4;

            for (int i = 0; i <= gridLines; i++) {

                double ratio = (double) i / gridLines;

                int y = plotY + plotH
                    - (int) Math.round(ratio * plotH);

                g2.setStroke(new BasicStroke(1f));

                g2.setColor(
                    i == 0
                        ? Palette.SECONDARY_COLOR
                        : Palette.BG_SECONDARY_COLOR
                );

                g2.drawLine(plotX, y, plotX + plotW, y);

                float value = minVal + (float) (ratio * valueSpan);

                String label = valueSpan < 5.0f
                    ? String.format(Locale.US, "%.1fms", value)
                    : String.format(Locale.US, "%.0fms", value);

                int labelX = Math.max(
                    content.x,
                    plotX - fm.stringWidth(label) - 6
                );

                int labelY = y + fm.getAscent() / 2 - 1;

                g2.setColor(Palette.SECONDARY_COLOR);
                g2.drawString(label, labelX, labelY);
            }

            // --------------------------------
            // EJES Y TIEMPO
            // --------------------------------

            g2.setColor(Palette.SECONDARY_COLOR);

            g2.drawLine(
                plotX,
                plotY,
                plotX,
                plotY + plotH
            );

            int totalIntervals = maxSamples - 1;

            double windowSeconds =
                totalIntervals * (double) samplePeriodMs / 1000.0;

            int timeY = plotY + plotH + fm.getAscent() + 3;

            for (int t = 0; t <= 2; t++) {

                double frac = t / 2.0;

                int tx = plotX + (int) Math.round(frac * plotW);

                g2.drawLine(
                    tx,
                    plotY + plotH,
                    tx,
                    plotY + plotH + 3
                );

                double secondsAgo = (1.0 - frac) * windowSeconds;

                String label = formatElapsedSeconds(secondsAgo);

                int offset = (t == 0)
                    ? 0
                    : (t == 2
                        ? -fm.stringWidth(label)
                        : -fm.stringWidth(label) / 2);

                g2.drawString(label, tx + offset, timeY);
            }

            // --------------------------------
            // SERIES POR IP
            // --------------------------------

            int totalSamples = 0;

            for (Map.Entry<String, List<Float>> entry : snapshot.entrySet()) {

                String ip = entry.getKey();
                List<Float> samples = entry.getValue();

                if (samples.isEmpty()) {
                    continue;
                }

                totalSamples++;

                g2.setColor(Palette.PRIMARY_COLOR);
                g2.setStroke(new BasicStroke(
                    2.0f,
                    BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND
                ));

                int startSlot = maxSamples - samples.size();

                int prevX = -1;
                int prevY = -1;

                for (int i = 0; i < samples.size(); i++) {

                    float value = samples.get(i);

                    int slot = startSlot + i;

                    double xFrac = (double) slot / totalIntervals;

                    double yFrac = Math.min(
                        1.0,
                        Math.max(0.0, (value - minVal) / valueSpan)
                    );

                    int px = plotX + (int) Math.round(xFrac * plotW);

                    int py = plotY + plotH
                        - (int) Math.round(yFrac * plotH);

                    if (prevX != -1) {
                        g2.drawLine(prevX, prevY, px, py);
                    }

                    prevX = px;
                    prevY = py;
                }

                // Punto de la última medición
                if (prevX != -1) {
                    g2.fillOval(prevX - 3, prevY - 3, 6, 6);
                }
            }

            // --------------------------------
            // READOUT
            // --------------------------------

            String readout = String.format(
                Locale.US,
                "IPS:%d | RATE:%dms",
                totalSamples,
                samplePeriodMs
            );

            int readoutX = Math.max(
                plotX,
                plotX + plotW - fm.stringWidth(readout)
            );

            int readoutY = Math.max(
                content.y + fm.getAscent(),
                plotY - 5
            );

            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(readout, readoutX, readoutY);

        } finally {
            g2.dispose();
        }
    }
}
