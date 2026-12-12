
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
import java.net.Socket;

import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;

public class ViewClusterPanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final double SPREAD_RATIO = 0.35;

    private final Servidor server;

    private int hoveredClientId = -1;
    private int selectedClientId = -1;

    public ViewClusterPanel(Servidor server) {
        super("VIEW.CLUSTER");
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
        ViewClusterPanel copy = new ViewClusterPanel(this.server);
        copy.selectedClientId = this.selectedClientId;
        return copy;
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
            return 0.5f;
        }

        if (value < 0.0f) {
            return 0.0f;
        }

        if (value > 1.0f) {
            return 1.0f;
        }

        return value;
    }

    // Pendiente moderada: concentra algo más hacia el centro que lo uniforme.
    private double slopeShapedOffset(float norm01) {
        double u = clamp01(norm01) * 2.0 - 1.0;
        double quadSigned = u * Math.abs(u);

        return 0.58 * u + 0.42 * quadSigned;
    }

    private ClusterLayout computeLayout(Rectangle area, int groupCount) {
        double aspect = (area.height > 0)
            ? ((double) area.width / area.height)
            : 1.0;

        int cols = (int) Math.round(
            Math.sqrt(groupCount * Math.max(0.25, aspect))
        );

        cols = Math.max(1, Math.min(groupCount, cols));

        int rows = Math.max(
            1,
            (int) Math.ceil((double) groupCount / cols)
        );

        double rawCellW = (double) area.width / cols;
        double rawCellH = (double) area.height / rows;

        double spread = Math.max(
            1.5,
            Math.min(rawCellW, rawCellH) * SPREAD_RATIO
        );

        double baseRadius = Math.max(
            1.2,
            Math.min(3.2, spread * 0.18)
        );

        // Margen interior para evitar que los cúmulos extremos
        // queden pegados a los bordes del panel.
        double padX = Math.min(
            area.width * 0.12,
            spread + baseRadius + 4.0
        );

        double padY = Math.min(
            area.height * 0.12,
            spread + baseRadius + 4.0
        );

        double innerX = area.x + padX;
        double innerY = area.y + padY;

        double innerW = Math.max(1.0, area.width - padX * 2.0);
        double innerH = Math.max(1.0, area.height - padY * 2.0);

        double cellW = innerW / cols;
        double cellH = innerH / rows;

        return new ClusterLayout(
            innerX,
            innerY,
            cols,
            cellW,
            cellH,
            spread,
            baseRadius
        );
    }

    private void groupCenter(ClusterLayout layout, int groupIndex, double[] out) {
        int row = groupIndex / layout.cols;
        int col = groupIndex % layout.cols;

        out[0] = layout.originX + (col + 0.5) * layout.cellW;
        out[1] = layout.originY + (row + 0.5) * layout.cellH;
    }

    private void clientPoint(
        ClusterLayout layout,
        int groupIndex,
        float x01,
        float y01,
        double[] centerBuf,
        double[] out
    ) {
        groupCenter(layout, groupIndex, centerBuf);

        out[0] = centerBuf[0] + slopeShapedOffset(x01) * layout.spread;
        out[1] = centerBuf[1] + slopeShapedOffset(y01) * layout.spread;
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

        Rectangle area = new Rectangle(
            content.x,
            content.y,
            content.width,
            Math.max(8, content.height - footerH)
        );

        int tamMaxGrupo = Math.max(1, server.getTamMaxGrupo());

        ClusterLayout layout = computeLayout(area, groupCount);

        int bestId = -1;

        double hitRadius = Math.max(4.5, layout.baseRadius + 2.0);
        double bestDistSq = hitRadius * hitRadius;

        double[] centerBuf = new double[2];
        double[] xy = new double[2];

        for (int id = 0; id <= maxId; id++) {
            if (sockets[id] == null) {
                continue;
            }

            int g = clientGroupIndex(id, tamMaxGrupo, groupCount);

            if (g < 0) {
                continue;
            }

            clientPoint(layout, g, xs[id], ys[id], centerBuf, xy);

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

            Rectangle area = new Rectangle(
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

            // Eliminar referencias a clientes desconectados.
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

            // No existe ningún grupo activo.
            if (groupCount <= 0) {
                hoveredClientId = -1;
                selectedClientId = -1;

                g2.setColor(Palette.PRIMARY_COLOR);

                g2.drawString(
                    "GROUPS:0  GROUP MAX:" + tamMaxGrupo + "  |  CLI:0",
                    content.x,
                    statusY
                );

                return;
            }

            ClusterLayout layout = computeLayout(area, groupCount);

            double[] centerBuf = new double[2];

            // Marcas centrales de cada grupo.
            g2.setStroke(new BasicStroke(0.75f));
            g2.setColor(Palette.SECONDARY_COLOR);

            int markHalf = (layout.spread >= 10.0) ? 2 : 1;

            for (int gIdx = 0; gIdx < groupCount; gIdx++) {
                groupCenter(layout, gIdx, centerBuf);

                int gx = (int) Math.round(centerBuf[0]);
                int gy = (int) Math.round(centerBuf[1]);

                g2.drawLine(
                    gx - markHalf,
                    gy,
                    gx + markHalf,
                    gy
                );

                g2.drawLine(
                    gx,
                    gy - markHalf,
                    gx,
                    gy + markHalf
                );
            }

            int activeClients = 0;

            double[] xy = new double[2];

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

                    float xNorm = clamp01(xs[id]);
                    float yNorm = clamp01(ys[id]);

                    clientPoint(
                        layout,
                        gIdx,
                        xNorm,
                        yNorm,
                        centerBuf,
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

            String status;

            if (inspectId >= 0) {
                int gIdx = clientGroupIndex(
                    inspectId,
                    tamMaxGrupo,
                    groupCount
                );

                status = String.format(
                    "ID:%03d  G:%02d  X:%.2f Y:%.2f  |  CLI:%d",
                    inspectId,
                    Math.max(0, gIdx),
                    clamp01(xs[inspectId]),
                    clamp01(ys[inspectId]),
                    activeClients
                );

            } else {
                status = String.format(
                    "GROUPS:%d  GROUP MAX:%d  |  CLI:%d",
                    groupCount,
                    tamMaxGrupo,
                    activeClients
                );
            }

            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(status, content.x, statusY);

        } finally {
            g2.dispose();
        }
    }

    private record ClusterLayout(
        double originX,
        double originY,
        int cols,
        double cellW,
        double cellH,
        double spread,
        double baseRadius
    ) {}
}
