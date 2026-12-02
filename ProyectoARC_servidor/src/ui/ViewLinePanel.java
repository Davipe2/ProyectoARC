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
import java.awt.geom.Ellipse2D;
import java.net.Socket;
import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;

public class ViewLinePanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final double PREFERRED_ROW_HEIGHT = 22.0;
    private static final double MIN_ROW_HEIGHT = 12.0;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;
    private int groupScrollOffset = 0;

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

        addMouseWheelListener(new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int notches = e.getWheelRotation();
                if (notches == 0) {
                    return;
                }
                // Rueda hacia arriba -> notches < 0 -> subir (disminuir offset hacia 0)
                // Rueda hacia abajo -> notches > 0 -> bajar (aumentar offset)
                setGroupScrollOffset(groupScrollOffset + notches * 2);
            }
        });
    }

    @Override
    protected ModulePanel copyState() {
        ViewLinePanel copy = new ViewLinePanel(this.server);
        copy.selectedClientId = this.selectedClientId;
        copy.setGroupScrollOffset(this.groupScrollOffset);
        return copy;
    }

    public void setGroupScrollOffset(int offset) {
        this.groupScrollOffset = Math.max(0, offset);
        repaint();
    }

    private int resolveGroupCount(SesionesCliente sesiones, int tamMaxGrupo, int maxId) {
        int groupsFromSesiones = (sesiones != null) ? sesiones.getNumGruposActivos() : 0;
        int groupsFromMaxId = (maxId >= 0)
            ? (maxId / Math.max(1, tamMaxGrupo)) + 1
            : 1;

        int total = Math.max(1, Math.max(groupsFromSesiones, groupsFromMaxId));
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

    private LineLayout computeLayout(Rectangle linesArea, int groupCount, boolean hasScroll) {
        int rightReserve = hasScroll ? 12 : 6;
        int lineStartX = linesArea.x + 6;
        int lineEndX = linesArea.x + linesArea.width - rightReserve;
        int lineWidth = Math.max(10, lineEndX - lineStartX);

        double idealRowHeight = (double) linesArea.height / Math.max(1, groupCount);
        double rowHeight;
        if (idealRowHeight >= MIN_ROW_HEIGHT) {
            rowHeight = Math.min(PREFERRED_ROW_HEIGHT, idealRowHeight);
        } else {
            rowHeight = MIN_ROW_HEIGHT;
        }

        double baseRadius = Math.max(1.25, Math.min(3.5, rowHeight * 0.42));

        return new LineLayout(
            lineStartX,
            lineWidth,
            rowHeight,
            baseRadius,
            linesArea.y
        );
    }

    private double lineCenterY(LineLayout layout, int visibleRowIndex) {
        return layout.topY + (visibleRowIndex + 0.5) * layout.rowHeight;
    }

    private double pointX(LineLayout layout, float coord01) {
        return layout.lineStartX + clamp01(coord01) * layout.lineWidth;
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

        FontMetrics fm = getFontMetrics(Palette.FONT_BODY);
        int footerH = fm.getHeight() + 6;
        Rectangle linesArea = new Rectangle(
            content.x,
            content.y,
            content.width,
            Math.max(8, content.height - footerH)
        );

        Socket[] sockets = sesiones.getSocketsTCP();
        float[] xs = sesiones.getCoordX();
        int maxId = Math.min(sesiones.getMaxIdRegistrado(), Math.min(sockets.length, xs.length) - 1);
        if (maxId < 0) {
            return -1;
        }

        int tamMaxGrupo = Math.max(1, server.getTamMaxGrupo());
        int groupCount = resolveGroupCount(sesiones, tamMaxGrupo, maxId);
        int visibleRows = Math.max(1, (int) Math.floor(linesArea.height / MIN_ROW_HEIGHT));
        int maxOffset = Math.max(0, groupCount - visibleRows);
        int clampedOffset = Math.min(groupScrollOffset, maxOffset);
        boolean hasScroll = maxOffset > 0;

        LineLayout layout = computeLayout(linesArea, groupCount, hasScroll);
        int firstGroup = hasScroll ? clampedOffset : 0;
        int lastGroup = hasScroll ? Math.min(groupCount, firstGroup + visibleRows) : groupCount;

        int bestId = -1;
        double hitRadius = Math.max(4.0, layout.baseRadius + 2.0);
        double bestDistSq = hitRadius * hitRadius;

        for (int id = 0; id <= maxId; id++) {
            if (sockets[id] == null) {
                continue;
            }
            int g = clientGroupIndex(id, tamMaxGrupo, groupCount);
            if (g < firstGroup || g >= lastGroup) {
                continue;
            }
            double cy = lineCenterY(layout, g - firstGroup);
            double cx = pointX(layout, xs[id]);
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

            SesionesCliente sesiones = (server != null) ? server.getSesiones() : null;
            int tamMaxGrupo = (server != null) ? Math.max(1, server.getTamMaxGrupo()) : 1;

            Socket[] sockets = (sesiones != null) ? sesiones.getSocketsTCP() : null;
            float[] xs = (sesiones != null) ? sesiones.getCoordX() : null;
            int maxId = (sesiones != null && sockets != null && xs != null)
                ? Math.min(sesiones.getMaxIdRegistrado(), Math.min(sockets.length, xs.length) - 1)
                : -1;

            int groupCount = resolveGroupCount(sesiones, tamMaxGrupo, maxId);
            int visibleRows = Math.max(1, (int) Math.floor(linesArea.height / MIN_ROW_HEIGHT));
            int maxOffset = Math.max(0, groupCount - visibleRows);
            if (groupScrollOffset > maxOffset) {
                groupScrollOffset = maxOffset;
            }
            boolean hasScroll = maxOffset > 0;

            LineLayout layout = computeLayout(linesArea, groupCount, hasScroll);
            int renderedRows = hasScroll ? Math.min(groupCount, visibleRows) : groupCount;
            int firstGroup = hasScroll ? groupScrollOffset : 0;
            int lastGroup = firstGroup + renderedRows;

            float lineStroke = (layout.rowHeight < 4.0) ? 0.65f : 1.0f;
            g2.setStroke(new BasicStroke(lineStroke));
            g2.setColor(Palette.AMBER_DIM);

            for (int rIdx = 0; rIdx < renderedRows; rIdx++) {
                int yLine = (int) Math.round(lineCenterY(layout, rIdx));
                g2.drawLine(layout.lineStartX, yLine, layout.lineStartX + layout.lineWidth, yLine);
            }

            int activeClients = 0;
            Ellipse2D.Double dot = new Ellipse2D.Double();

            if (sockets != null && xs != null && maxId >= 0) {
                for (int id = 0; id <= maxId; id++) {
                    if (sockets[id] == null) {
                        continue;
                    }
                    int gIdx = clientGroupIndex(id, tamMaxGrupo, groupCount);
                    if (gIdx < 0) {
                        continue;
                    }

                    activeClients++;
                    if (gIdx < firstGroup || gIdx >= lastGroup) {
                        continue;
                    }

                    double cy = lineCenterY(layout, gIdx - firstGroup);
                    float xNorm = clamp01(xs[id]);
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
            }

            // Indicador minimalista de scroll si hay mas grupos de los que caben con MIN_ROW_HEIGHT
            if (hasScroll) {
                int trackX = linesArea.x + linesArea.width - 4;
                int trackY = linesArea.y;
                int trackH = (int) Math.max(8, renderedRows * layout.rowHeight);

                g2.setStroke(new BasicStroke(1.0f));
                g2.setColor(Palette.AMBER_DIM);
                g2.drawLine(trackX, trackY, trackX, trackY + trackH);

                int thumbH = Math.max(8, (int) ((renderedRows / (double) groupCount) * trackH));
                int scrollableTrack = Math.max(0, trackH - thumbH);
                double progressFromTop = groupScrollOffset / (double) maxOffset;
                int thumbY = trackY + (int) Math.round(progressFromTop * scrollableTrack);

                g2.setColor(Palette.AMBER_PRIMARY);
                g2.fillRect(trackX - 1, thumbY, 3, thumbH);
            }

            int statusY = content.y + content.height - 2;
            int inspectId = -1;
            if (sockets != null && xs != null && maxId >= 0) {
                if (hoveredClientId >= 0 && hoveredClientId <= maxId && sockets[hoveredClientId] != null) {
                    inspectId = hoveredClientId;
                } else if (selectedClientId >= 0 && selectedClientId <= maxId && sockets[selectedClientId] != null) {
                    inspectId = selectedClientId;
                }
            }

            String status;
            if (inspectId >= 0) {
                float val = clamp01(xs[inspectId]);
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