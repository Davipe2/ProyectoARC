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

public class ViewPolarPanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final double TWO_PI = Math.PI * 2.0;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;

    public ViewPolarPanel(Servidor server) {
        super("VIEW.POLAR");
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
        ViewPolarPanel copy = new ViewPolarPanel(this.server);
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

    private PolarLayout computeLayout(Rectangle polarArea, int groupCount) {
        double cx = polarArea.x + polarArea.width * 0.5;
        double cy = polarArea.y + polarArea.height * 0.5;
        double maxRadius = Math.max(6.0, Math.min(polarArea.width, polarArea.height) * 0.5 - 6.0);
        double minRadius = Math.min(4.0, maxRadius * 0.12);
        double usableSpan = Math.max(2.0, maxRadius - minRadius);
        double ringStep = usableSpan / Math.max(1, groupCount);
        double baseRadius = Math.max(1.2, Math.min(3.5, ringStep * 0.45));

        return new PolarLayout(cx, cy, minRadius, ringStep, baseRadius);
    }

    private double radiusForGroup(PolarLayout layout, int groupIndex) {
        return layout.minRadius + (groupIndex + 1) * layout.ringStep;
    }

    private double[] pointXY(PolarLayout layout, int groupIndex, float coord01, double[] out) {
        double r = radiusForGroup(layout, groupIndex);
        double angle = clamp01(coord01) * TWO_PI;
        out[0] = layout.cx + r * Math.cos(angle);
        out[1] = layout.cy + r * Math.sin(angle);
        return out;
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
        Rectangle polarArea = new Rectangle(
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
        PolarLayout layout = computeLayout(polarArea, groupCount);

        int bestId = -1;
        double hitRadius = Math.max(4.5, layout.baseRadius + 2.0);
        double bestDistSq = hitRadius * hitRadius;
        double[] xy = new double[2];

        for (int id = 0; id < coords.size(); id++) {
            float[] par = coords.get(id);
            if (par == null) {
                continue;
            }
            int g = clientGroupIndex(id, tamMaxGrupo, groupCount);
            if (g < 0) {
                continue;
            }
            pointXY(layout, g, par[0], xy);
            double dx = px - xy[0];
            double dy = py - xy[1];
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
            Rectangle polarArea = new Rectangle(
                content.x,
                content.y,
                content.width,
                Math.max(8, content.height - footerH)
            );

            int tamMaxGrupo = (server != null) ? Math.max(1, server.getTamMaxGrupo()) : 1;
            ArrayList<float[]> coords = snapshotCoords();
            int groupCount = resolveGroupCount(tamMaxGrupo, coords.size());
            PolarLayout layout = computeLayout(polarArea, groupCount);

            // Dibujar circunferencias concéntricas para cada grupo
            float ringStroke = (layout.ringStep < 3.5) ? 0.6f : 0.9f;
            g2.setStroke(new BasicStroke(ringStroke));
            g2.setColor(Palette.AMBER_DIM);
            Ellipse2D.Double circle = new Ellipse2D.Double();

            for (int gIdx = 0; gIdx < groupCount; gIdx++) {
                double r = radiusForGroup(layout, gIdx);
                circle.setFrame(layout.cx - r, layout.cy - r, r * 2.0, r * 2.0);
                g2.draw(circle);
            }

            // Dibujar cada cliente en su circunferencia según su coordenada angular [0, 1.0]
            int activeClients = 0;
            double[] xy = new double[2];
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
                float xNorm = clamp01(par[0]);
                pointXY(layout, gIdx, xNorm, xy);
                boolean focused = (id == hoveredClientId) || (id == selectedClientId);

                double rDot = focused ? Math.max(2.2, layout.baseRadius * 1.35) : layout.baseRadius;
                dot.setFrame(xy[0] - rDot, xy[1] - rDot, rDot * 2.0, rDot * 2.0);

                g2.setColor(focused ? Palette.AMBER_PRIMARY : Palette.AMBER_DIM);
                g2.fill(dot);

                if (rDot >= 1.5 || focused) {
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
                status = String.format("ID:%03d  G:%02d  A:%.3f  |  CLI:%d", inspectId, Math.max(0, gIdx), val, activeClients);
            } else {
                status = String.format("GROUPS:%d  GROUP MAX:%d  |  CLI:%d", groupCount, tamMaxGrupo, activeClients);
            }

            g2.setColor(Palette.AMBER_PRIMARY);
            g2.drawString(status, content.x, statusY);
        } finally {
            g2.dispose();
        }
    }

    private record PolarLayout(
        double cx,
        double cy,
        double minRadius,
        double ringStep,
        double baseRadius
    ) {}
}