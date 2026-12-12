package ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Composite;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.net.Socket;
import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;

/**
 * Vista tridimensional de grupos: cada grupo se representa como una esfera
 * independiente. Las esferas se muestran simultáneamente en profundidad y
 * la rueda desplaza la ventana de grupos visibles.
 */
public class ViewSpherePanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final int MAX_VISIBLE_SPHERES = 12;
    private static final double MIN_SPHERE_SPAN = 25.0;

    // Indicador curvo de desplazamiento, conservando el arco de ViewPolarPanel.
    private static final double RANGE_ARC_START_DEG = -45.0;
    private static final double RANGE_ARC_EXTENT_DEG = 90.0;
    private static final double ARC_RADIUS_OFFSET = 9.0;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;
    private int sphereScrollOffset = 0;

    public ViewSpherePanel(Servidor server) {
        super("VIEW.SPHERE");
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

        addMouseWheelListener(new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int notches = e.getWheelRotation();
                if (notches != 0) {
                    // Mismo sentido que ViewPlanePanel: rueda hacia abajo avanza.
                    setSphereScrollOffset(sphereScrollOffset + notches);
                }
            }
        });
    }

    @Override
    protected ModulePanel copyState() {
        ViewSpherePanel copy = new ViewSpherePanel(this.server);
        copy.selectedClientId = this.selectedClientId;
        copy.setSphereScrollOffset(this.sphereScrollOffset);
        return copy;
    }

    public void setSphereScrollOffset(int offset) {
        this.sphereScrollOffset = Math.max(0, offset);
        repaint();
    }

    private int resolveGroupCount(SesionesCliente sesiones) {
        if (sesiones == null) return 0;
        return Math.min(sesiones.getNumGruposActivos(), MAX_SUPPORTED_GROUPS);
    }

    private int clientGroupIndex(int clientId, int tamMaxGrupo, int groupCount) {
        if (clientId < 0 || groupCount <= 0) return -1;
        int group = clientId / Math.max(1, tamMaxGrupo);
        return (group < groupCount) ? group : -1;
    }

    private float clamp01(float value) {
        if (Float.isNaN(value)) return 0.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private int computeVisibleSphereCount(Rectangle area, int groupCount) {
        int bySize = Math.max(1, Math.min(MAX_VISIBLE_SPHERES,
            (int) Math.floor(Math.min(area.width, area.height) / MIN_SPHERE_SPAN)));
        return Math.min(groupCount, bySize);
    }

    private Rectangle sphereArea(Rectangle area, boolean hasScroll) {
        int pad = 8;
        int rightPad = hasScroll ? 18 : 8;
        return new Rectangle(area.x + pad, area.y + pad,
            Math.max(20, area.width - pad - rightPad),
            Math.max(20, area.height - pad * 2));
    }

    private SphereGeometry geometry(Rectangle area, int layer, int visibleCount) {
        // layer 0 queda al fondo; la última esfera es la más próxima.
        double depth = (visibleCount > 1)
            ? layer / (double) (visibleCount - 1) : 1.0;
        double scale = 0.34 + 0.66 * depth;
        double maxRadius = Math.max(8.0,
            Math.min(area.width, area.height) * 0.46 * scale);
        double cx = area.x + area.width * 0.5;
        // La profundidad también desplaza ligeramente el centro hacia el fondo.
        double cy = area.y + area.height * (0.50 - 0.035 * (1.0 - depth));
        return new SphereGeometry(cx, cy, maxRadius, depth);
    }

    /**
     * Proyección ortográfica de una esfera. X representa longitud y Y latitud.
     * El hemisferio posterior se conserva con menor opacidad para sugerir volumen.
     */
    private double[] project(SphereGeometry sphere, float x, float y, double[] out) {
        double longitude = clamp01(x) * Math.PI * 2.0;
        double latitude = (clamp01(y) - 0.5) * Math.PI;
        double cosLat = Math.cos(latitude);
        double sx = cosLat * Math.sin(longitude);
        double sy = Math.sin(latitude);
        double sz = cosLat * Math.cos(longitude);

        out[0] = sphere.cx + sx * sphere.radius;
        out[1] = sphere.cy - sy * sphere.radius;
        out[2] = sz; // profundidad local: +1 delante, -1 detrás
        return out;
    }

    private int findNearestClientId(int px, int py) {
        if (server == null) return -1;
        SesionesCliente sesiones = server.getSesiones();
        if (sesiones == null) return -1;

        Rectangle content = getContentBounds();
        if (content.width <= 12 || content.height <= 12) return -1;

        FontMetrics fm = getFontMetrics(Palette.FONT_BODY);
        Rectangle area = new Rectangle(content.x, content.y, content.width,
            Math.max(8, content.height - fm.getHeight() - 6));

        Socket[] sockets = sesiones.getSocketsTCP();
        float[] xs = sesiones.getCoordX();
        float[] ys = sesiones.getCoordY();
        if (sockets == null || xs == null || ys == null) return -1;

        int maxId = Math.min(sockets.length, Math.min(xs.length, ys.length)) - 1;
        if (maxId < 0) return -1;

        int tamMaxGrupo = Math.max(1, server.getTamMaxGrupo());
        int groupCount = resolveGroupCount(sesiones);

        if (groupCount <= 0) return -1;

        int visibleCount = computeVisibleSphereCount(area, groupCount);
        int maxOffset = Math.max(0, groupCount - visibleCount);
        int firstGroup = Math.min(sphereScrollOffset, maxOffset);
        Rectangle drawArea = sphereArea(area, maxOffset > 0);

        int bestId = -1;
        double bestDistSq = 8.0 * 8.0;
        double[] p = new double[3];

        // La esfera frontal se prueba primero para resolver solapamientos.
        for (int layer = visibleCount - 1; layer >= 0; layer--) {
            int targetGroup = firstGroup + layer;
            SphereGeometry sphere = geometry(drawArea, layer, visibleCount);
            for (int id = 0; id <= maxId; id++) {
                if (sockets[id] == null ||
                    clientGroupIndex(id, tamMaxGrupo, groupCount) != targetGroup) continue;

                project(sphere, xs[id], ys[id], p);
                double dx = px - p[0], dy = py - p[1];
                double distSq = dx * dx + dy * dy;
                if (distSq <= bestDistSq) {
                    bestDistSq = distSq;
                    bestId = id;
                }
            }
            if (bestId >= 0) break;
        }
        return bestId;
    }

    private void drawSphere(Graphics2D g2, SphereGeometry sphere, boolean front) {
        double r = sphere.radius;
        Ellipse2D.Double outline = new Ellipse2D.Double(
            sphere.cx - r, sphere.cy - r, r * 2.0, r * 2.0);

        float fillAlpha = (float) (0.015 + 0.055 * sphere.depth);
        float lineAlpha = (float) (0.12 + 0.62 * sphere.depth);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fillAlpha));
        g2.setColor(Palette.SECONDARY_COLOR);
        g2.fill(outline);

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, lineAlpha));
        g2.setColor(front ? Palette.PRIMARY_COLOR : Palette.SECONDARY_COLOR);
        g2.setStroke(new BasicStroke(front ? 1.25f : 0.75f));
        g2.draw(outline);

        // Meridianos y ecuador: dan volumen sin convertir la esfera en un plano.
        Ellipse2D.Double meridian = new Ellipse2D.Double(
            sphere.cx - r * 0.38, sphere.cy - r, r * 0.76, r * 2.0);
        Ellipse2D.Double equator = new Ellipse2D.Double(
            sphere.cx - r, sphere.cy - r * 0.34, r * 2.0, r * 0.68);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
            (float) (0.07 + 0.30 * sphere.depth)));
        g2.setStroke(new BasicStroke(0.65f));
        g2.draw(meridian);
        g2.draw(equator);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Rectangle content = getContentBounds();
        if (content.width <= 12 || content.height <= 12) return;

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Palette.FONT_BODY);
            FontMetrics fm = g2.getFontMetrics();

            int footerH = fm.getHeight() + 6;
            Rectangle area = new Rectangle(content.x, content.y, content.width,
                Math.max(8, content.height - footerH));

            SesionesCliente sesiones = (server != null) ? server.getSesiones() : null;
            int tamMaxGrupo = (server != null) ? Math.max(1, server.getTamMaxGrupo()) : 1;
            Socket[] sockets = (sesiones != null) ? sesiones.getSocketsTCP() : null;
            float[] xs = (sesiones != null) ? sesiones.getCoordX() : null;
            float[] ys = (sesiones != null) ? sesiones.getCoordY() : null;

            int maxId = (sockets != null && xs != null && ys != null)
                ? Math.min(sockets.length, Math.min(xs.length, ys.length)) - 1
                : -1;

            int groupCount = resolveGroupCount(sesiones);
            if (hoveredClientId >= 0 &&
                (sockets == null || hoveredClientId > maxId || sockets[hoveredClientId] == null)) {
                hoveredClientId = -1;
            }

            if (selectedClientId >= 0 &&
                (sockets == null || selectedClientId > maxId || sockets[selectedClientId] == null)) {
                selectedClientId = -1;
            }
            int visibleCount = computeVisibleSphereCount(area, groupCount);
            int maxOffset = Math.max(0, groupCount - visibleCount);
            if (groupCount <= 0) {
                sphereScrollOffset = 0;
                hoveredClientId = -1;
                selectedClientId = -1;

                g2.setColor(Palette.PRIMARY_COLOR);
                g2.drawString("GRPS:0  SPH:0  |  CLI:0",
                    content.x, content.y + content.height - 2);
                return;
            }
            if (sphereScrollOffset > maxOffset) sphereScrollOffset = maxOffset;
            boolean hasScroll = maxOffset > 0;
            int firstGroup = sphereScrollOffset;
            int lastGroup = firstGroup + visibleCount;
            Rectangle drawArea = sphereArea(area, hasScroll);

            Composite originalComposite = g2.getComposite();

            // Esferas traseras primero; las delanteras se superponen con mayor opacidad.
            for (int layer = 0; layer < visibleCount; layer++) {
                SphereGeometry sphere = geometry(drawArea, layer, visibleCount);
                drawSphere(g2, sphere, layer == visibleCount - 1);
            }

            int hoveredGroup = (hoveredClientId >= 0)
                ? clientGroupIndex(hoveredClientId, tamMaxGrupo, groupCount) : -1;

            int activeClients = 0;
            double[] p = new double[3];
            Ellipse2D.Double dot = new Ellipse2D.Double();

            if (sockets != null && xs != null && ys != null && maxId >= 0) {
                for (int id = 0; id <= maxId; id++) {
                    if (sockets[id] == null) continue;
                    int group = clientGroupIndex(id, tamMaxGrupo, groupCount);
                    if (group < 0) continue;
                    activeClients++;
                    if (group < firstGroup || group >= lastGroup) continue;

                    int layer = group - firstGroup;
                    SphereGeometry sphere = geometry(drawArea, layer, visibleCount);
                    project(sphere, xs[id], ys[id], p);

                    boolean focused = id == hoveredClientId || id == selectedClientId;
                    boolean sameHoveredGroup = hoveredGroup >= 0 && group == hoveredGroup;
                    double backFactor = (p[2] + 1.0) * 0.5;
                    float alpha = focused ? 1.0f : sameHoveredGroup ? 0.95f
                        : (float) ((0.22 + 0.58 * sphere.depth) * (0.38 + 0.62 * backFactor));
                    double radius = focused ? 3.8 : sameHoveredGroup ? 2.8
                        : 1.45 + 1.15 * sphere.depth;

                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
                        Math.max(0.08f, Math.min(1.0f, alpha))));
                    dot.setFrame(p[0] - radius, p[1] - radius, radius * 2.0, radius * 2.0);
                    g2.setColor((focused || sameHoveredGroup)
                        ? Palette.PRIMARY_COLOR : Palette.SECONDARY_COLOR);
                    g2.fill(dot);

                    if (focused || sameHoveredGroup || radius >= 1.8) {
                        g2.setColor(Palette.PRIMARY_COLOR);
                        g2.setStroke(new BasicStroke(focused ? 1.45f : 0.7f));
                        g2.draw(dot);
                    }
                }
            }

            g2.setComposite(originalComposite);

            // Scrollbar curvada: misma geometría angular que el indicador Polar.
            if (hasScroll) {
                double arcR = Math.min(area.width, area.height) * 0.49 + ARC_RADIUS_OFFSET;
                double cx = area.x + area.width * 0.5;
                double cy = area.y + area.height * 0.5;
                double thumbFraction = Math.min(1.0, visibleCount / (double) groupCount);
                double thumbExtent = Math.max(8.0, RANGE_ARC_EXTENT_DEG * thumbFraction);
                double scrollable = Math.max(0.0, RANGE_ARC_EXTENT_DEG - thumbExtent);
                double progress = maxOffset > 0 ? sphereScrollOffset / (double) maxOffset : 0.0;
                double thumbStart = RANGE_ARC_START_DEG + RANGE_ARC_EXTENT_DEG - thumbExtent - progress * scrollable;

                g2.setStroke(new BasicStroke(1.0f));
                g2.setColor(Palette.SECONDARY_COLOR);
                g2.draw(new Arc2D.Double(cx - arcR, cy - arcR, arcR * 2, arcR * 2,
                    RANGE_ARC_START_DEG, RANGE_ARC_EXTENT_DEG, Arc2D.OPEN));
                g2.setStroke(new BasicStroke(2.2f));
                g2.setColor(Palette.PRIMARY_COLOR);
                g2.draw(new Arc2D.Double(cx - arcR, cy - arcR, arcR * 2, arcR * 2,
                    thumbStart, thumbExtent, Arc2D.OPEN));
            }

            int inspectId = -1;
            if (sockets != null && maxId >= 0) {
                if (hoveredClientId >= 0 && hoveredClientId <= maxId && sockets[hoveredClientId] != null)
                    inspectId = hoveredClientId;
                else if (selectedClientId >= 0 && selectedClientId <= maxId && sockets[selectedClientId] != null)
                    inspectId = selectedClientId;
            }

            String rangeSuffix = hasScroll
                ? String.format("  RNG:%02d-%02d", firstGroup, Math.max(firstGroup, lastGroup - 1)) : "";
            String status;
            if (inspectId >= 0) {
                int group = clientGroupIndex(inspectId, tamMaxGrupo, groupCount);
                status = String.format("ID:%03d  G:%02d  X:%.2f Y:%.2f  |  CLI:%d%s",
                    inspectId, Math.max(0, group), clamp01(xs[inspectId]),
                    clamp01(ys[inspectId]), activeClients, rangeSuffix);
            } else {
                status = String.format("GRPS:%d  SPH:%d  |  CLI:%d%s",
                    groupCount, visibleCount, activeClients, rangeSuffix);
            }
            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(status, content.x, content.y + content.height - 2);
        } finally {
            g2.dispose();
        }
    }

    private record SphereGeometry(double cx, double cy, double radius, double depth) {}
}
