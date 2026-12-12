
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
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.net.Socket;

import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;

public class ViewPolarPanel extends ModulePanel {

    private static final double TWO_PI = Math.PI * 2.0;
    private static final double MIN_RING_STEP = 12.0;
    private static final double OUTER_MARGIN = 11.0;
    private static final double ARC_RADIUS_OFFSET = 10.0;

    // Sector del arco indicador en grados.
    private static final double RANGE_ARC_START_DEG = -45.0;
    private static final double RANGE_ARC_EXTENT_DEG = 90.0;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;
    private int ringScrollOffset = 0;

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

        addMouseWheelListener(new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int notches = e.getWheelRotation();

                if (notches == 0) {
                    return;
                }

                setRingScrollOffset(ringScrollOffset + notches * 2);
            }
        });
    }

    @Override
    protected ModulePanel copyState() {
        ViewPolarPanel copy = new ViewPolarPanel(this.server);
        copy.selectedClientId = this.selectedClientId;
        copy.setRingScrollOffset(this.ringScrollOffset);
        return copy;
    }

    public void setRingScrollOffset(int offset) {
        this.ringScrollOffset = Math.max(0, offset);
        repaint();
    }

    private int resolveGroupCount(SesionesCliente sesiones) {
        if (sesiones == null) {
            return 0;
        }

        return sesiones.getNumGruposActivos();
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

        double maxRadius = Math.max(
            6.0,
            Math.min(polarArea.width, polarArea.height) * 0.5 - OUTER_MARGIN
        );

        double minRadius = Math.min(4.0, maxRadius * 0.12);
        double usableSpan = Math.max(2.0, maxRadius - minRadius);

        double idealStep = usableSpan / Math.max(1, groupCount);

        double ringStep = (idealStep >= MIN_RING_STEP)
            ? idealStep
            : MIN_RING_STEP;

        double baseRadius = Math.max(
            1.2,
            Math.min(3.5, ringStep * 0.35)
        );

        return new PolarLayout(
            cx,
            cy,
            minRadius,
            maxRadius,
            ringStep,
            baseRadius,
            usableSpan
        );
    }

    private double radiusForVisibleRing(
        PolarLayout layout,
        int visibleRingIndex
    ) {
        return layout.minRadius + (visibleRingIndex + 1) * layout.ringStep;
    }

    private double[] pointXY(
        PolarLayout layout,
        int visibleRingIndex,
        float coord01,
        double[] out
    ) {
        double r = radiusForVisibleRing(layout, visibleRingIndex);
        double angle = clamp01(coord01) * TWO_PI;

        out[0] = layout.cx + r * Math.cos(angle);
        out[1] = layout.cy + r * Math.sin(angle);

        return out;
    }

    private int calculateVisibleRings(Rectangle polarArea, int groupCount) {
        if (groupCount <= 0) {
            return 0;
        }

        double maxRadius = Math.max(
            6.0,
            Math.min(polarArea.width, polarArea.height) * 0.5 - OUTER_MARGIN
        );

        double minRadius = Math.min(4.0, maxRadius * 0.12);
        double usableSpan = Math.max(2.0, maxRadius - minRadius);

        return Math.max(
            1,
            (int) Math.floor(usableSpan / MIN_RING_STEP)
        );
    }

    private int findNearestClientId(int px, int py) {
        if (server == null) {
            return -1;
        }

        SesionesCliente sesiones = server.getSesiones();

        if (sesiones == null) {
            return -1;
        }

        Rectangle content = getContentBounds();

        if (content.width <= 12 || content.height <= 12) {
            return -1;
        }

        Socket[] sockets = sesiones.getSocketsTCP();
        float[] xs = sesiones.getCoordX();

        if (sockets == null || xs == null) {
            return -1;
        }

        int maxId = Math.min(sockets.length, xs.length) - 1;

        if (maxId < 0) {
            return -1;
        }

        int groupCount = resolveGroupCount(sesiones);

        if (groupCount <= 0) {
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

        int tamMaxGrupo = Math.max(1, server.getTamMaxGrupo());

        int visibleRings = calculateVisibleRings(polarArea, groupCount);
        int maxOffset = Math.max(0, groupCount - visibleRings);

        int clampedOffset = Math.min(ringScrollOffset, maxOffset);
        boolean hasScroll = maxOffset > 0;

        PolarLayout layout = computeLayout(polarArea, groupCount);

        int renderedRings = hasScroll
            ? Math.min(groupCount, visibleRings)
            : groupCount;

        int firstGroup = hasScroll ? clampedOffset : 0;
        int lastGroup = firstGroup + renderedRings;

        int bestId = -1;

        double hitRadius = Math.max(4.5, layout.baseRadius + 2.0);
        double bestDistSq = hitRadius * hitRadius;

        double[] xy = new double[2];

        for (int id = 0; id <= maxId; id++) {
            if (sockets[id] == null) {
                continue;
            }

            int g = clientGroupIndex(id, tamMaxGrupo, groupCount);

            if (g < firstGroup || g >= lastGroup) {
                continue;
            }

            pointXY(layout, g - firstGroup, xs[id], xy);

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

            int footerH = fm.getHeight() + 6;

            Rectangle polarArea = new Rectangle(
                content.x,
                content.y,
                content.width,
                Math.max(8, content.height - footerH)
            );

            SesionesCliente sesiones = (server != null)
                ? server.getSesiones()
                : null;

            int tamMaxGrupo = (server != null)
                ? Math.max(1, server.getTamMaxGrupo())
                : 1;

            Socket[] sockets = (sesiones != null)
                ? sesiones.getSocketsTCP()
                : null;

            float[] xs = (sesiones != null)
                ? sesiones.getCoordX()
                : null;

            int maxId = (sockets != null && xs != null)
                ? Math.min(sockets.length, xs.length) - 1
                : -1;

            // Limpiar referencias a clientes desconectados.
            if (sockets == null) {
                hoveredClientId = -1;
                selectedClientId = -1;
            } else {
                if (hoveredClientId >= 0
                    && (hoveredClientId > maxId
                    || sockets[hoveredClientId] == null)) {
                    hoveredClientId = -1;
                }

                if (selectedClientId >= 0
                    && (selectedClientId > maxId
                    || sockets[selectedClientId] == null)) {
                    selectedClientId = -1;
                }
            }

            int groupCount = resolveGroupCount(sesiones);

            int statusY = content.y + content.height - 2;

            // Estado vacío: no hay grupos activos.
            if (groupCount <= 0) {
                hoveredClientId = -1;
                selectedClientId = -1;
                ringScrollOffset = 0;

                g2.setColor(Palette.PRIMARY_COLOR);

                g2.drawString(
                    "GRPS:0  GRP MAX:" + tamMaxGrupo + "  |  CLI:0",
                    content.x,
                    statusY
                );

                return;
            }

            int visibleRings = calculateVisibleRings(polarArea, groupCount);
            int maxOffset = Math.max(0, groupCount - visibleRings);

            if (ringScrollOffset > maxOffset) {
                ringScrollOffset = maxOffset;
            }

            boolean hasScroll = maxOffset > 0;

            PolarLayout layout = computeLayout(polarArea, groupCount);

            int renderedRings = hasScroll
                ? Math.min(groupCount, visibleRings)
                : groupCount;

            int firstGroup = hasScroll ? ringScrollOffset : 0;
            int lastGroup = firstGroup + renderedRings;

            // Dibujar circunferencias concéntricas visibles.
            float ringStroke = (layout.ringStep < 3.5)
                ? 0.6f
                : 0.9f;

            g2.setStroke(new BasicStroke(ringStroke));
            g2.setColor(Palette.SECONDARY_COLOR);

            Ellipse2D.Double circle = new Ellipse2D.Double();

            for (int rIdx = 0; rIdx < renderedRings; rIdx++) {
                double r = radiusForVisibleRing(layout, rIdx);

                circle.setFrame(
                    layout.cx - r,
                    layout.cy - r,
                    r * 2.0,
                    r * 2.0
                );

                g2.draw(circle);
            }

            // Dibujar clientes en sus circunferencias.
            int activeClients = 0;

            double[] xy = new double[2];
            Ellipse2D.Double dot = new Ellipse2D.Double();

            if (sockets != null && xs != null && maxId >= 0) {
                for (int id = 0; id <= maxId; id++) {
                    if (sockets[id] == null) {
                        continue;
                    }

                    int gIdx = clientGroupIndex(
                        id,
                        tamMaxGrupo,
                        groupCount
                    );

                    if (gIdx < 0) {
                        continue;
                    }

                    activeClients++;

                    if (gIdx < firstGroup || gIdx >= lastGroup) {
                        continue;
                    }

                    float xNorm = clamp01(xs[id]);

                    pointXY(
                        layout,
                        gIdx - firstGroup,
                        xNorm,
                        xy
                    );

                    boolean focused =
                        (id == hoveredClientId)
                        || (id == selectedClientId);

                    double rDot = focused
                        ? Math.max(2.2, layout.baseRadius * 1.35)
                        : layout.baseRadius;

                    dot.setFrame(
                        xy[0] - rDot,
                        xy[1] - rDot,
                        rDot * 2.0,
                        rDot * 2.0
                    );

                    g2.setColor(
                        focused
                            ? Palette.PRIMARY_COLOR
                            : Palette.SECONDARY_COLOR
                    );

                    g2.fill(dot);

                    if (rDot >= 1.5 || focused) {
                        g2.setColor(Palette.PRIMARY_COLOR);

                        g2.setStroke(
                            new BasicStroke(focused ? 1.4f : 0.8f)
                        );

                        g2.draw(dot);
                    }
                }
            }

            // Arco perimetral que indica el rango visible.
            if (hasScroll) {
                double arcR = layout.maxRadius + ARC_RADIUS_OFFSET;

                if (arcR > 4.0) {
                    double thumbFraction = Math.min(
                        1.0,
                        renderedRings / (double) groupCount
                    );

                    double thumbExtentDeg = Math.max(
                        8.0,
                        RANGE_ARC_EXTENT_DEG * thumbFraction
                    );

                    double scrollableDeg = Math.max(
                        0.0,
                        RANGE_ARC_EXTENT_DEG - thumbExtentDeg
                    );

                    double progress = (maxOffset > 0)
                        ? (ringScrollOffset / (double) maxOffset)
                        : 0.0;

                    double thumbStartDeg =
                        RANGE_ARC_START_DEG
                        + RANGE_ARC_EXTENT_DEG
                        - thumbExtentDeg
                        - progress * scrollableDeg;

                    g2.setStroke(new BasicStroke(1.0f));
                    g2.setColor(Palette.SECONDARY_COLOR);

                    g2.draw(new Arc2D.Double(
                        layout.cx - arcR,
                        layout.cy - arcR,
                        arcR * 2.0,
                        arcR * 2.0,
                        RANGE_ARC_START_DEG,
                        RANGE_ARC_EXTENT_DEG,
                        Arc2D.OPEN
                    ));

                    g2.setStroke(new BasicStroke(2.2f));
                    g2.setColor(Palette.PRIMARY_COLOR);

                    g2.draw(new Arc2D.Double(
                        layout.cx - arcR,
                        layout.cy - arcR,
                        arcR * 2.0,
                        arcR * 2.0,
                        thumbStartDeg,
                        thumbExtentDeg,
                        Arc2D.OPEN
                    ));
                }
            }

            // Información del cliente seleccionado o bajo el cursor.
            int inspectId = -1;

            if (sockets != null && xs != null && maxId >= 0) {
                if (hoveredClientId >= 0
                    && hoveredClientId <= maxId
                    && sockets[hoveredClientId] != null) {

                    inspectId = hoveredClientId;

                } else if (selectedClientId >= 0
                    && selectedClientId <= maxId
                    && sockets[selectedClientId] != null) {

                    inspectId = selectedClientId;
                }
            }

            String rangeSuffix = hasScroll
                ? String.format(
                    "  RNG:%02d-%02d",
                    firstGroup,
                    Math.max(firstGroup, lastGroup - 1)
                )
                : "";

            String status;

            if (inspectId >= 0) {
                float val = clamp01(xs[inspectId]);

                int gIdx = clientGroupIndex(
                    inspectId,
                    tamMaxGrupo,
                    groupCount
                );

                status = String.format(
                    "ID:%03d  G:%02d  A:%.3f  |  CLI:%d%s",
                    inspectId,
                    Math.max(0, gIdx),
                    val,
                    activeClients,
                    rangeSuffix
                );

            } else {
                status = String.format(
                    "GRPS:%d  GRP MAX:%d  |  CLI:%d%s",
                    groupCount,
                    tamMaxGrupo,
                    activeClients,
                    rangeSuffix
                );
            }

            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(status, content.x, statusY);

        } finally {
            g2.dispose();
        }
    }

    private record PolarLayout(
        double cx,
        double cy,
        double minRadius,
        double maxRadius,
        double ringStep,
        double baseRadius,
        double usableSpan
    ) {}
}
