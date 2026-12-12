package ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import proyectoarc_servidor.Servidor;

public class LatencyGraphPanel extends ModulePanel {

    private static final int DEFAULT_SAMPLE_PERIOD_MS = 1000;
    private static final int DEFAULT_MAX_SAMPLES = 120;
    private static final int AXIS_PAD_LEFT = 46;
    private static final int AXIS_PAD_BOTTOM = 22;
    private static final int AXIS_PAD_TOP = 18;
    private static final int AXIS_PAD_RIGHT = 12;

    private final Servidor servidor;
    private final int samplePeriodMs;
    private final int maxSamples;
    private final Deque<Float> history;

    public LatencyGraphPanel(Servidor servidor) {
        this(servidor, DEFAULT_SAMPLE_PERIOD_MS, DEFAULT_MAX_SAMPLES);
    }

    public LatencyGraphPanel(Servidor servidor, int samplePeriodMs, int maxSamples) {
        super("LATENCY.GRAPH");
        if (samplePeriodMs <= 0) {
            throw new IllegalArgumentException("samplePeriodMs debe ser > 0: " + samplePeriodMs);
        }
        if (maxSamples < 2) {
            throw new IllegalArgumentException("maxSamples debe ser >= 2: " + maxSamples);
        }
        this.servidor = servidor;
        this.samplePeriodMs = samplePeriodMs;
        this.maxSamples = maxSamples;
        this.history = new ArrayDeque<>(maxSamples);
        recordSample();
    }

    private LatencyGraphPanel(Servidor servidor, int samplePeriodMs, int maxSamples, Deque<Float> initialHistory) {
        super("LATENCY.GRAPH");
        this.servidor = servidor;
        this.samplePeriodMs = samplePeriodMs;
        this.maxSamples = maxSamples;
        this.history = new ArrayDeque<>(maxSamples);
        if (initialHistory != null) {
            for (Float val : initialHistory) {
                if (val != null) {
                    pushSample(val);
                }
            }
        }
    }

    public int getSamplePeriodMs() {
        return samplePeriodMs;
    }

    public int getMaxSamples() {
        return maxSamples;
    }

    public void recordSample() {
        pushSample(readLatency());
    }

    private void pushSample(float latency) {
        if (history.size() >= maxSamples) {
            history.pollFirst();
        }
        history.addLast(latency);
    }

    private float readLatency() {
        if (servidor == null) {
            return 0.0f;
        }
        float value = servidor.getLatenciaMedia();
        return (Float.isFinite(value) && value >= 0.0f) ? value : 0.0f;
    }

    private String formatElapsedSeconds(double secondsAgo) {
        if (Math.abs(secondsAgo) < 0.05) {
            return "0s";
        }
        if (Math.abs(secondsAgo) < 10.0 && Math.abs((secondsAgo * 10.0) % 10.0) > 0.05) {
            return String.format(Locale.US, "%.1fs", -secondsAgo);
        }
        return String.format(Locale.US, "%.0fs", -secondsAgo);
    }

    private float[] computeVerticalBounds(float[] samples, int count, float current) {
        float minVal = current;
        float maxVal = current;
        double sum = current;
        int n = 1;

        for (int i = 0; i < count; i++) {
            float v = samples[i];
            if (v < minVal) {
                minVal = v;
            }
            if (v > maxVal) {
                maxVal = v;
            }
            sum += v;
            n++;
        }

        double mean = sum / n;
        double span = maxVal - minVal;
        double minCenteredSpan = Math.max(2.0, Math.abs(mean) * 0.25);

        if (span < minCenteredSpan) {
            double halfBand = minCenteredSpan * 0.5;
            double low = Math.max(0.0, mean - halfBand);
            double high = low + halfBand * 2.0;
            return new float[]{(float) low, (float) high};
        }

        double pad = span * 0.15;
        double low = Math.max(0.0, minVal - pad * 0.5);
        double high = maxVal + pad * 0.5;
        if (high <= low) {
            high = low + 1.0;
        }
        return new float[]{(float) low, (float) high};
    }

    @Override
    protected ModulePanel copyState() {
        return new LatencyGraphPanel(
            this.servidor,
            this.samplePeriodMs,
            this.maxSamples,
            new ArrayDeque<>(this.history)
        );
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Rectangle content = getContentBounds();
        Rectangle selfBounds = getBounds();
        Rectangle parentBounds = (getParent() != null) ? getParent().getBounds() : selfBounds;

        int plotX = content.x + AXIS_PAD_LEFT;
        int plotY = content.y + AXIS_PAD_TOP;
        int maxPlotW = Math.max(0, Math.min(content.width - AXIS_PAD_LEFT - AXIS_PAD_RIGHT,
                parentBounds.width - plotX - AXIS_PAD_RIGHT));
        int plotH = Math.max(0, content.height - AXIS_PAD_TOP - AXIS_PAD_BOTTOM);

        if (maxPlotW <= 4 || plotH <= 4) {
            return;
        }

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            float[] samples = new float[history.size()];
            int count = 0;
            for (Float val : history) {
                if (val != null && Float.isFinite(val) && val >= 0.0f) {
                    samples[count++] = val;
                }
            }

            float current = readLatency();
            float[] bounds = computeVerticalBounds(samples, count, current);
            float minVal = bounds[0];
            float maxVal = bounds[1];
            float valueSpan = Math.max(0.0001f, maxVal - minVal);

            g2.setFont(Palette.FONT_BODY);
            FontMetrics fm = g2.getFontMetrics();

            // Rejilla horizontal y etiquetas de escala en ms (eje Y)
            int gridLines = 4;
            for (int i = 0; i <= gridLines; i++) {
                double ratio = (double) i / gridLines;
                int y = plotY + plotH - (int) Math.round(ratio * plotH);

                g2.setColor(i == 0 ? Palette.SECONDARY_COLOR : Palette.BG_SECONDARY_COLOR);
                g2.setStroke(new BasicStroke(1f));
                g2.drawLine(plotX, y, plotX + maxPlotW, y);

                float labelVal = minVal + (float) (ratio * valueSpan);
                String label = (valueSpan < 5.0f)
                    ? String.format(Locale.US, "%.1fms", labelVal)
                    : String.format(Locale.US, "%.0fms", labelVal);
                int labelX = Math.max(content.x, plotX - fm.stringWidth(label) - 6);
                int labelY = y + fm.getAscent() / 2 - 1;
                g2.setColor(Palette.SECONDARY_COLOR);
                g2.drawString(label, labelX, labelY);
            }

            // Eje vertical izquierdo y marcas de tiempo fijas de la ventana configurada
            g2.setColor(Palette.SECONDARY_COLOR);
            g2.drawLine(plotX, plotY, plotX, plotY + plotH);

            int totalIntervals = Math.max(1, maxSamples - 1);
            double fullWindowSeconds = (totalIntervals * (double) samplePeriodMs) / 1000.0;

            int timeTicks = 2; // inicio fijo (-fullWindowSeconds), mitad, fin (0s)
            int timeY = plotY + plotH + fm.getAscent() + 3;
            for (int t = 0; t <= timeTicks; t++) {
                double frac = (double) t / timeTicks;
                int tx = plotX + (int) Math.round(frac * maxPlotW);
                g2.setColor(Palette.SECONDARY_COLOR);
                g2.drawLine(tx, plotY + plotH, tx, plotY + plotH + 3);

                double secondsAgo = (1.0 - frac) * fullWindowSeconds;
                String tLabel = formatElapsedSeconds(secondsAgo);
                int labelOffsetX = (t == 0) ? 0 : (t == timeTicks ? -fm.stringWidth(tLabel) : -fm.stringWidth(tLabel) / 2);
                g2.drawString(tLabel, tx + labelOffsetX, timeY);
            }

            // Serie temporal anclada al extremo derecho (0s): las muestras nuevas entran por la derecha
            // y el tramo izquierdo sin datos queda vacío hasta que se acumulen más muestras
            if (count >= 2) {
                g2.setColor(Palette.PRIMARY_COLOR);
                g2.setStroke(new BasicStroke(2f));

                int startSlot = Math.max(0, maxSamples - count);
                int prevX = -1;
                int prevY = -1;
                for (int i = 0; i < count; i++) {
                    int slotIndex = startSlot + i;
                    double xFrac = (double) slotIndex / totalIntervals;
                    double yFrac = Math.min(1.0, Math.max(0.0, (samples[i] - minVal) / valueSpan));

                    int px = plotX + (int) Math.round(xFrac * maxPlotW);
                    int py = plotY + plotH - (int) Math.round(yFrac * plotH);

                    if (prevX != -1) {
                        g2.drawLine(prevX, prevY, px, py);
                    }
                    prevX = px;
                    prevY = py;
                }
            }


            String readout = String.format(Locale.US, "AVG:%.1fms | RATE:%dms", current,samplePeriodMs);
            int readoutX = Math.max(plotX, plotX + maxPlotW - fm.stringWidth(readout));
            int readoutY = Math.max(content.y + fm.getAscent(), plotY - 3);
            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(readout, readoutX, readoutY);
        } finally {
            g2.dispose();
        }
    }
}