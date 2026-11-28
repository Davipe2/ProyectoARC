package ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;
import proyectoarc_servidor.Servidor;

public class ViewLinePanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final double PREFERRED_ROW_HEIGHT = 22.0;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;

    public ViewLinePanel(Servidor server) {
        super("VIEW.LINE");
        this.server = server;
        installMouseListeners();
    }

    private void installMouseListeners() {
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int hit = findNearestClientId(e.getX(), e.getY());
                if (hit != hoveredClientId) {
                    hoveredClientId = hit;
                    repaint();
                }
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent e) {
                if (hoveredClientId != -1) {
                    hoveredClientId = -1;
                    repaint();
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                int hit = findNearestClientId(e.getX(), e.getY());
                selectedClientId = (hit == selectedClientId) ? -1 : hit;
                repaint();
            }
        });
    }

    @Override
    protected ModulePanel copyState() {
        ViewLinePanel copy = new ViewLinePanel(this.server);
        copy.selectedClientId = this.selectedClientId;
        return copy;
    }

    private ArrayList<float[]> snapshotCoords() {
        if (server == null) {
            return new ArrayList<>();
        }
        ArrayList<float[]> raw = server.getCoordsClientes();
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        synchronized (raw) {
            ArrayList<float[]> copy = new ArrayList<>(raw.size());
            for (float[] entry : raw) {
                copy.add((entry != null && entry.length >= 1) ? new float[]{entry[0]} : null);
            }
            return copy;
        }
    }

    private int resolveGroupCount(int tamMaxGrupo, int coordsSize) {
        int groupsFromOcupacion = 0;
        if (server != null) {
            List<Integer> ocupacion = server.getOcupacion();
            if (ocupacion != null && !ocupacion.isEmpty()) {
                groupsFromOcupacion = ocupacion.size();
            }
        }
        int groupsFromCoords = (coordsSize > 0)
            ? ((coordsSize - 1) / Math.max(1, tamMaxGrupo)) + 1
            : 1;

        int total = Math.max(1, Math.max(groupsFromOcupacion, groupsFromCoords));
        return Math.min(total, MAX_SUPPORTED_GROUPS);
    }

    private int clientGroupIndex(int clientId, int tamMaxGrupo, int groupCount) {
        if (clientId < 0 || groupCount <= 0) {
            return -1;
        }
        int g = clientId / Math.max(1, tamMaxGrupo);
        return (g < groupCount) ? g : -1;
    }

    private float clamp01(float value) {
        if (Float.isNaN(value)) {
            return 0.0f;
        }
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 1.0f) {
            return 1.0f;
        }
        return value;
    }

    private LineLayout computeLayout(Rectangle linesArea, int groupCount) {
        int lineStartX = linesArea.x + 6;
        int lineEndX = linesArea.x + linesArea.width - 6;
        int lineWidth = Math.max(10, lineEndX - lineStartX);

        double rowHeight = Math.min(
            PREFERRED_ROW_HEIGHT,
            (double) linesArea.height / Math.max(1, groupCount)
        );

        double baseRadius = Math.max(1.25, Math.min(3.5, rowHeight * 0.42));

        return new LineLayout(
            lineStartX,
            lineWidth,
            rowHeight,
            baseRadius,
            linesArea.y
        );
    }

    private double lineCenterY(LineLayout layout, int groupIndex) {
        return layout.topY + (groupIndex + 0.5) * layout.rowHeight;
    }

    private double pointX(LineLayout layout, float coord01) {
        return layout.lineStartX + clamp01(coord01) * layout.lineWidth;
    }

    private int findNearestClientId(int px, int py) {
        if (server == null) {
            return -1;
        }
        Rectangle content = getContentBounds();
        if (content.width <= 12 || content.height <= 12) {
            return -1;
        }

        FontMetrics fm = getFontMetrics(Palette.FONT_BODY);
        int footerH = fm.getHeight() + 6;
        Rectangle linesArea = new Rectangle(
            content.x,
            content.y,
            content.width,
            Math.max(8, content.height - footerH)
        );

        ArrayList<float[]> coords = snapshotCoords();
        if (coords.isEmpty()) {
            return -1;
        }

        int tamMaxGrupo = Math.max(1, server.getTamMaxGrupo());
        int groupCount = resolveGroupCount(tamMaxGrupo, coords.size());
        LineLayout layout = computeLayout(linesArea, groupCount);

        int bestId = -1;
        double hitRadius = Math.max(4.0, layout.baseRadius + 2.0);
        double bestDistSq = hitRadius * hitRadius;

        for (int id = 0; id < coords.size(); id++) {
            float[] par = coords.get(id);
            if (par == null) {
                continue;
            }
            int g = clientGroupIndex(id, tamMaxGrupo, groupCount);
            if (g < 0) {
                continue;
            }
            double cy = lineCenterY(layout, g);
            double cx = pointX(layout, par[0]);
            double dx = px - cx;
            double dy = py - cy;
            double distSq = dx * dx + dy * dy;
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                bestId = id;
            }
        }

        return bestId;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Rectangle content = getContentBounds();
        if (content.width <= 12 || content.height <= 12) {
            return;
        }

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Palette.FONT_BODY);
            FontMetrics fm = g2.getFontMetrics();

            int footerH = fm.getHeight() + 6;
            Rectangle linesArea = new Rectangle(
                content.x,
                content.y,
                content.width,
                Math.max(8, content.height - footerH)
            );

            int tamMaxGrupo = (server != null) ? Math.max(1, server.getTamMaxGrupo()) : 1;
            ArrayList<float[]> coords = snapshotCoords();
            int groupCount = resolveGroupCount(tamMaxGrupo, coords.size());
            LineLayout layout = computeLayout(linesArea, groupCount);

            float lineStroke = (layout.rowHeight < 4.0) ? 0.65f : 1.0f;
            g2.setStroke(new BasicStroke(lineStroke));
            g2.setColor(Palette.AMBER_DIM);

            for (int gIdx = 0; gIdx < groupCount; gIdx++) {
                int yLine = (int) Math.round(lineCenterY(layout, gIdx));
                g2.drawLine(layout.lineStartX, yLine, layout.lineStartX + layout.lineWidth, yLine);
            }

            int activeClients = 0;
            Ellipse2D.Double dot = new Ellipse2D.Double();

            for (int id = 0; id < coords.size(); id++) {
                float[] par = coords.get(id);
                if (par == null) {
                    continue;
                }
                int gIdx = clientGroupIndex(id, tamMaxGrupo, groupCount);
                if (gIdx < 0) {
                    continue;
                }

                activeClients++;
                double cy = lineCenterY(layout, gIdx);
                float xNorm = clamp01(par[0]);
                double cx = pointX(layout, xNorm);
                boolean focused = (id == hoveredClientId) || (id == selectedClientId);

                double r = focused ? Math.max(2.2, layout.baseRadius * 1.35) : layout.baseRadius;
                dot.setFrame(cx - r, cy - r, r * 2.0, r * 2.0);

                g2.setColor(focused ? Palette.AMBER_PRIMARY : Palette.AMBER_DIM);
                g2.fill(dot);

                if (r >= 1.5 || focused) {
                    g2.setColor(Palette.AMBER_PRIMARY);
                    g2.setStroke(new BasicStroke(focused ? 1.4f : 0.8f));
                    g2.draw(dot);
                }
            }

            int statusY = content.y + content.height - 2;
            int inspectId = (hoveredClientId >= 0 && hoveredClientId < coords.size() && coords.get(hoveredClientId) != null)
                ? hoveredClientId
                : ((selectedClientId >= 0 && selectedClientId < coords.size() && coords.get(selectedClientId) != null)
                    ? selectedClientId
                    : -1);

            String status;
            if (inspectId >= 0) {
                float val = clamp01(coords.get(inspectId)[0]);
                int gIdx = clientGroupIndex(inspectId, tamMaxGrupo, groupCount);
                status = String.format("ID:%03d  G:%02d  X:%.3f  |  CLI:%d", inspectId, Math.max(0, gIdx), val, activeClients);
            } else {
                status = String.format("GROUPS:%d  GROUP MAX:%d  |  CLI:%d", groupCount, tamMaxGrupo, activeClients);
            }

            g2.setColor(Palette.AMBER_PRIMARY);
            g2.drawString(status, content.x, statusY);
        } finally {
            g2.dispose();
        }
    }

    private record LineLayout(
        int lineStartX,
        int lineWidth,
        double rowHeight,
        double baseRadius,
        double topY
    ) {}
}