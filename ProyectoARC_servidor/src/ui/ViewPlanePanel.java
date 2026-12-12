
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
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.net.Socket;

import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;

public class ViewPlanePanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final int MAX_VISIBLE_PLANES = 12;
    private static final double MIN_PLANE_SPAN = 28.0;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;
    private int planeScrollOffset = 0;

    public ViewPlanePanel(Servidor server) {
        super("VIEW.PLANE");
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

                setPlaneScrollOffset(planeScrollOffset + notches);
            }
        });
    }

    @Override
    protected ModulePanel copyState() {
        ViewPlanePanel copy = new ViewPlanePanel(this.server);
        copy.selectedClientId = this.selectedClientId;
        copy.setPlaneScrollOffset(this.planeScrollOffset);
        return copy;
    }

    public void setPlaneScrollOffset(int offset) {
        this.planeScrollOffset = Math.max(0, offset);
        repaint();
    }

    private int resolveGroupCount(SesionesCliente sesiones) {
        if (sesiones == null) {
            return 0;
        }

        return Math.min(
            sesiones.getNumGruposActivos(),
            MAX_SUPPORTED_GROUPS
        );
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

    private int computeVisiblePlaneCount(Rectangle planeArea, int groupCount) {
        if (groupCount <= 0) {
            return 0;
        }

        int bySize = Math.max(
            1,
            Math.min(
                MAX_VISIBLE_PLANES,
                (int) Math.floor(
                    Math.min(planeArea.width, planeArea.height) / MIN_PLANE_SPAN
                )
            )
        );

        return Math.min(groupCount, bySize);
    }

    private Rectangle sharedPlaneBounds(Rectangle planeArea, boolean hasScroll) {
        int leftPad = 6;
        int topPad = 6;
        int bottomPad = 6;
        int rightPad = hasScroll ? 12 : 6;

        int w = Math.max(20, planeArea.width - leftPad - rightPad);
        int h = Math.max(20, planeArea.height - topPad - bottomPad);

        return new Rectangle(
            planeArea.x + leftPad,
            planeArea.y + topPad,
            w,
            h
        );
    }

    private void buildChamferedFrame(
        Path2D.Double path,
        Rectangle r,
        double chamfer
    ) {
        double c = Math.max(
            0.0,
            Math.min(chamfer, Math.min(r.width, r.height) * 0.15)
        );

        double x0 = r.x;
        double y0 = r.y;
        double x1 = r.x + r.width;
        double y1 = r.y + r.height;

        path.reset();
        path.moveTo(x0 + c, y0);
        path.lineTo(x1 - c, y0);
        path.lineTo(x1, y0 + c);
        path.lineTo(x1, y1 - c);
        path.lineTo(x1 - c, y1);
        path.lineTo(x0 + c, y1);
        path.lineTo(x0, y1 - c);
        path.lineTo(x0, y0 + c);
        path.closePath();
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
        float[] ys = sesiones.getCoordY();

        if (sockets == null || xs == null || ys == null) {
            return -1;
        }

        int maxId = Math.min(
            sockets.length,
            Math.min(xs.length, ys.length)
        ) - 1;

        if (maxId < 0) {
            return -1;
        }

        int groupCount = resolveGroupCount(sesiones);

        if (groupCount <= 0) {
            return -1;
        }

        FontMetrics fm = getFontMetrics(Palette.FONT_BODY);
        int footerH = fm.getHeight() + 6;

        Rectangle planeArea = new Rectangle(
            content.x,
            content.y,
            content.width,
            Math.max(8, content.height - footerH)
        );

        int tamMaxGrupo = Math.max(1, server.getTamMaxGrupo());

        int visibleCount = computeVisiblePlaneCount(
            planeArea,
            groupCount
        );

        int maxOffset = Math.max(0, groupCount - visibleCount);
        int clampedOffset = Math.min(planeScrollOffset, maxOffset);

        boolean hasScroll = maxOffset > 0;

        int firstGroup = clampedOffset;
        int lastGroup = firstGroup + visibleCount;

        Rectangle frameRect = sharedPlaneBounds(planeArea, hasScroll);

        int inset = 5;

        int innerX = frameRect.x + inset;
        int innerY = frameRect.y + inset;

        int innerW = Math.max(8, frameRect.width - inset * 2);
        int innerH = Math.max(8, frameRect.height - inset * 2);

        int bestId = -1;
        double bestDistSq = 6.5 * 6.5;

        // Se comprueban primero los planos superiores.
        for (int layer = visibleCount - 1; layer >= 0; layer--) {
            int targetGroup = firstGroup + layer;

            for (int id = 0; id <= maxId; id++) {
                if (sockets[id] == null) {
                    continue;
                }

                if (clientGroupIndex(id, tamMaxGrupo, groupCount) != targetGroup) {
                    continue;
                }

                double cx = innerX + clamp01(xs[id]) * innerW;
                double cy = innerY + (1.0 - clamp01(ys[id])) * innerH;

                double dx = px - cx;
                double dy = py - cy;

                double distSq = dx * dx + dy * dy;

                if (distSq <= bestDistSq) {
                    bestDistSq = distSq;
                    bestId = id;
                }
            }

            if (bestId >= 0) {
                break;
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

            Rectangle planeArea = new Rectangle(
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

            float[] ys = (sesiones != null)
                ? sesiones.getCoordY()
                : null;

            int maxId = (sockets != null && xs != null && ys != null)
                ? Math.min(
                    sockets.length,
                    Math.min(xs.length, ys.length)
                ) - 1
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

            // Estado vacío.
            if (groupCount <= 0) {
                hoveredClientId = -1;
                selectedClientId = -1;
                planeScrollOffset = 0;

                g2.setColor(Palette.PRIMARY_COLOR);

                g2.drawString(
                    "GRPS:0  GRP MAX:" + tamMaxGrupo + "  |  CLI:0",
                    content.x,
                    statusY
                );

                return;
            }

            int visibleCount = computeVisiblePlaneCount(
                planeArea,
                groupCount
            );

            int maxOffset = Math.max(0, groupCount - visibleCount);

            if (planeScrollOffset > maxOffset) {
                planeScrollOffset = maxOffset;
            }

            boolean hasScroll = maxOffset > 0;

            int firstGroup = planeScrollOffset;
            int lastGroup = firstGroup + visibleCount;

            Rectangle frameRect = sharedPlaneBounds(
                planeArea,
                hasScroll
            );

            int inset = 5;

            int innerX = frameRect.x + inset;
            int innerY = frameRect.y + inset;

            int innerW = Math.max(8, frameRect.width - inset * 2);
            int innerH = Math.max(8, frameRect.height - inset * 2);

            Composite originalComposite = g2.getComposite();

            Path2D.Double framePath = new Path2D.Double();

            buildChamferedFrame(framePath, frameRect, 7.0);

            int midX = frameRect.x + frameRect.width / 2;
            int midY = frameRect.y + frameRect.height / 2;

            g2.setComposite(
                AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER,
                    0.22f
                )
            );

            g2.setColor(Palette.SECONDARY_COLOR);
            g2.setStroke(new BasicStroke(0.65f));

            g2.drawLine(innerX, midY, innerX + innerW, midY);
            g2.drawLine(midX, innerY, midX, innerY + innerH);

            // Representación de los planos.
            for (int layer = 0; layer < visibleCount; layer++) {
                double depthRatio = (visibleCount > 1)
                    ? (layer / (double) (visibleCount - 1))
                    : 1.0;

                boolean isTopLayer = (layer == visibleCount - 1);

                float fillAlpha = (float) (0.02 + 0.05 * depthRatio);
                float strokeAlpha = (float) (0.20 + 0.65 * depthRatio);

                g2.setComposite(
                    AlphaComposite.getInstance(
                        AlphaComposite.SRC_OVER,
                        fillAlpha
                    )
                );

                g2.setColor(Palette.SECONDARY_COLOR);
                g2.fill(framePath);

                g2.setComposite(
                    AlphaComposite.getInstance(
                        AlphaComposite.SRC_OVER,
                        strokeAlpha
                    )
                );

                g2.setColor(
                    isTopLayer
                        ? Palette.PRIMARY_COLOR
                        : Palette.SECONDARY_COLOR
                );

                g2.setStroke(
                    new BasicStroke(isTopLayer ? 1.2f : 0.75f)
                );

                g2.draw(framePath);
            }

            int hoveredGroup = -1;

            if (hoveredClientId >= 0
                && hoveredClientId <= maxId
                && sockets != null
                && sockets[hoveredClientId] != null) {

                hoveredGroup = clientGroupIndex(
                    hoveredClientId,
                    tamMaxGrupo,
                    groupCount
                );
            }

            int activeClients = 0;

            Ellipse2D.Double dot = new Ellipse2D.Double();

            if (sockets != null && xs != null && ys != null && maxId >= 0) {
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

                    int layer = gIdx - firstGroup;

                    double depthRatio = (visibleCount > 1)
                        ? (layer / (double) (visibleCount - 1))
                        : 1.0;

                    boolean focused =
                        (id == hoveredClientId)
                        || (id == selectedClientId);

                    boolean sameHoveredGroup =
                        hoveredGroup >= 0 && gIdx == hoveredGroup;

                    double px = innerX + clamp01(xs[id]) * innerW;
                    double py = innerY + (1.0 - clamp01(ys[id])) * innerH;

                    float ptAlpha;

                    if (focused) {
                        ptAlpha = 1.0f;
                    } else if (sameHoveredGroup) {
                        ptAlpha = 0.85f;
                    } else {
                        ptAlpha = (float) (0.30 + 0.65 * depthRatio);
                    }

                    double radius;

                    if (focused) {
                        radius = 3.8;
                    } else if (sameHoveredGroup) {
                        radius = 2.8;
                    } else {
                        radius = 1.7 + 1.1 * depthRatio;
                    }

                    g2.setComposite(
                        AlphaComposite.getInstance(
                            AlphaComposite.SRC_OVER,
                            ptAlpha
                        )
                    );

                    dot.setFrame(
                        px - radius,
                        py - radius,
                        radius * 2.0,
                        radius * 2.0
                    );

                    g2.setColor(
                        (focused || sameHoveredGroup)
                            ? Palette.PRIMARY_COLOR
                            : Palette.SECONDARY_COLOR
                    );

                    g2.fill(dot);

                    if (focused || sameHoveredGroup || radius >= 1.8) {
                        g2.setColor(Palette.PRIMARY_COLOR);

                        g2.setStroke(
                            new BasicStroke(focused ? 1.5f : 0.75f)
                        );

                        g2.draw(dot);
                    }
                }
            }

            g2.setComposite(originalComposite);

            // Indicador vertical de desplazamiento.
            if (hasScroll) {
                int trackX = planeArea.x + planeArea.width - 4;
                int trackY = frameRect.y + 4;

                int trackH = Math.max(12, frameRect.height - 8);

                g2.setStroke(new BasicStroke(1.0f));
                g2.setColor(Palette.SECONDARY_COLOR);

                g2.drawLine(
                    trackX,
                    trackY,
                    trackX,
                    trackY + trackH
                );

                int thumbH = Math.max(
                    10,
                    (int) Math.round(
                        (visibleCount / (double) groupCount) * trackH
                    )
                );

                thumbH = Math.min(trackH, thumbH);

                int scrollableTrack = Math.max(0, trackH - thumbH);

                double progress = (maxOffset > 0)
                    ? (planeScrollOffset / (double) maxOffset)
                    : 0.0;

                int thumbY = trackY + (int) Math.round(
                    progress * scrollableTrack
                );

                g2.setStroke(new BasicStroke(2.2f));
                g2.setColor(Palette.PRIMARY_COLOR);

                g2.drawLine(
                    trackX,
                    thumbY,
                    trackX,
                    thumbY + thumbH
                );
            }

            // Información del cliente seleccionado o bajo el cursor.
            int inspectId = -1;

            if (sockets != null && xs != null && ys != null && maxId >= 0) {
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
                int gIdx = clientGroupIndex(
                    inspectId,
                    tamMaxGrupo,
                    groupCount
                );

                status = String.format(
                    "ID:%03d  G:%02d  X:%.2f Y:%.2f  |  CLI:%d%s",
                    inspectId,
                    Math.max(0, gIdx),
                    clamp01(xs[inspectId]),
                    clamp01(ys[inspectId]),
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
}
