package ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayDeque;
import java.util.Deque;
import proyectoarc_servidor.Servidor;

public class LatencyGraphPanel extends ModulePanel {

    private static final int SAMPLE_PERIOD_SECONDS = 1;
    private static final int MAX_SAMPLES = 120; // 120 s = 2 min a 1 muestra/seg
    private static final int AXIS_PAD_LEFT = 44;
    private static final int AXIS_PAD_BOTTOM = 22;
    private static final int AXIS_PAD_TOP = 12;
    private static final int AXIS_PAD_RIGHT = 12;

    private final Servidor servidor;
    private final Deque<Float> history = new ArrayDeque<>(MAX_SAMPLES);

    public LatencyGraphPanel(Servidor servidor) {
        super("LATENCY.GRAPH");
        this.servidor = servidor;
        recordSample();
    }

    private LatencyGraphPanel(Servidor servidor, Deque<Float> initialHistory) {
        super("LATENCY.GRAPH");
        this.servidor = servidor;
        if (initialHistory != null) {
            for (Float val : initialHistory) {
                pushSample(val);
            }
        }
    }

    public void recordSample() {
        pushSample(readLatency());
    }

    private void pushSample(float latency) {
        if (history.size() >= MAX_SAMPLES) {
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

    @Override
    protected ModulePanel copyState() {
        return new LatencyGraphPanel(this.servidor, new ArrayDeque<>(this.history));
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

            Float[] samples = history.toArray(new Float[0]);
            float current = readLatency();
            float maxVal = 10.0f;
            for (float v : samples) {
                if (v > maxVal) {
                    maxVal = v;
                }
            }
            if (current > maxVal) {
                maxVal = current;
            }
            maxVal *= 1.15f;

            g2.setFont(Palette.FONT_BODY);
            FontMetrics fm = g2.getFontMetrics();

            // Rejilla horizontal y etiquetas de escala en ms (eje Y)
            int gridLines = 4;
            for (int i = 0; i <= gridLines; i++) {
                double ratio = (double) i / gridLines;
                int y = plotY + plotH - (int) Math.round(ratio * plotH);

                g2.setColor(i == 0 ? Palette.AMBER_DIM : Palette.BG_ELEVATED);
                g2.setStroke(new BasicStroke(1f));
                g2.drawLine(plotX, y, plotX + maxPlotW, y);

                float labelVal = (float) (ratio * maxVal);
                String label = String.format("%.0fms", labelVal);
                int labelX = Math.max(content.x, plotX - fm.stringWidth(label) - 6);
                int labelY = y + fm.getAscent() / 2 - 1;
                g2.setColor(Palette.AMBER_DIM);
                g2.drawString(label, labelX, labelY);
            }

            // Eje vertical izquierdo y marcas de tiempo en el eje X
            g2.setColor(Palette.AMBER_DIM);
            g2.drawLine(plotX, plotY, plotX, plotY + plotH);

            int totalSeconds = (MAX_SAMPLES - 1) * SAMPLE_PERIOD_SECONDS;
            int timeTicks = 2; // inicio (-totalSeconds), mitad, fin (0s)
            int timeY = plotY + plotH + fm.getAscent() + 3;
            for (int t = 0; t <= timeTicks; t++) {
                double frac = (double) t / timeTicks;
                int tx = plotX + (int) Math.round(frac * maxPlotW);
                g2.setColor(Palette.AMBER_DIM);
                g2.drawLine(tx, plotY + plotH, tx, plotY + plotH + 3);

                int secOffset = -Math.round((float) ((1.0 - frac) * totalSeconds));
                String tLabel = (secOffset == 0) ? "0s" : secOffset + "s";
                int labelOffsetX = (t == 0) ? 0 : (t == timeTicks ? -fm.stringWidth(tLabel) : -fm.stringWidth(tLabel) / 2);
                g2.drawString(tLabel, tx + labelOffsetX, timeY);
            }

            // Serie temporal anclada a la ventana completa de MAX_SAMPLES
            if (samples.length >= 2) {
                g2.setColor(Palette.AMBER_PRIMARY);
                g2.setStroke(new BasicStroke(2f));

                int startSlot = MAX_SAMPLES - samples.length;
                int denom = Math.max(1, MAX_SAMPLES - 1);

                int prevX = -1;
                int prevY = -1;
                for (int i = 0; i < samples.length; i++) {
                    int slotIndex = startSlot + i;
                    double xFrac = (double) slotIndex / denom;
                    double yFrac = Math.min(1.0, Math.max(0.0, samples[i] / maxVal));

                    int px = plotX + (int) Math.round(xFrac * maxPlotW);
                    int py = plotY + plotH - (int) Math.round(yFrac * plotH);

                    if (prevX != -1) {
                        g2.drawLine(prevX, prevY, px, py);
                    }
                    prevX = px;
                    prevY = py;
                }
            }

            // Lectura actual alineada a la derecha de la línea de tiempo
            /*String readout = String.format("AVG: %.2f ms  |  %ds", current, samples.length * SAMPLE_PERIOD_SECONDS);
            int readoutX = Math.max(plotX, plotX + maxPlotW - fm.stringWidth(readout));
            g2.setColor(Palette.AMBER_PRIMARY);
            g2.drawString(readout, readoutX, timeY);*/
        } finally {
            g2.dispose();
        }
    }
}