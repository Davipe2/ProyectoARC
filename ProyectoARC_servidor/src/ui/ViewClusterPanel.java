
package ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.ArrayList;
import java.util.Comparator;

import java.net.Socket;

import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;

public class ViewClusterPanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;

    private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

    private static final float HUB_ALPHA = 0.65f;
    private static final float LINK_ALPHA = 0.24f;
    private static final float SECONDARY_LINK_ALPHA = 0.12f;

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
        ViewClusterPanel copy = new ViewClusterPanel(server);
        copy.selectedClientId = selectedClientId;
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

    private int clientGroupIndex(
        int clientId,
        int tamMaxGrupo,
        int groupCount
    ) {
        if (clientId < 0 || groupCount <= 0) {
            return -1;
        }

        int group = clientId / Math.max(1, tamMaxGrupo);

        return (group < groupCount) ? group : -1;
    }

    private float clamp01(float value) {
        if (Float.isNaN(value)) {
            return 0.5f;
        }

        return Math.max(0.0f, Math.min(1.0f, value));
    }

    /*
     * Cada grupo ocupa una posición dentro de una distribución
     * de espiral áurea. Esto evita la apariencia de cuadrícula.
     */
    private ClusterLayout computeLayout(
        Rectangle area,
        int groupCount
    ) {
        double aspect = (area.height > 0)
            ? (double) area.width / area.height
            : 1.0;

        double density = Math.sqrt(Math.max(1, groupCount));

        double cellW = area.width / density;
        double cellH = area.height / density;

        double spread = Math.max(
            2.0,
            Math.min(cellW, cellH) * 0.40
        );

        double baseRadius = Math.max(
            1.2,
            Math.min(3.0, spread * 0.14)
        );

        double centerX = area.x + area.width * 0.5;
        double centerY = area.y + area.height * 0.5;

        double radiusX = Math.max(
            1.0,
            area.width * 0.34
        );

        double radiusY = Math.max(
            1.0,
            area.height * 0.34
        );

        return new ClusterLayout(
            centerX,
            centerY,
            radiusX,
            radiusY,
            spread,
            baseRadius,
            groupCount
        );
    }

    private void groupCenter(
        ClusterLayout layout,
        int groupIndex,
        double[] out
    ) {
        if (layout.groupCount <= 1) {
            out[0] = layout.centerX;
            out[1] = layout.centerY;
            return;
        }

        double t = (groupIndex + 0.5) / layout.groupCount;

        double radius = Math.sqrt(t);
        double angle = groupIndex * GOLDEN_ANGLE;

        out[0] = layout.centerX
            + Math.cos(angle) * radius * layout.radiusX;

        out[1] = layout.centerY
            + Math.sin(angle) * radius * layout.radiusY;
    }

    /*
     * X determina el ángulo de la órbita.
     * Y determina la distancia al núcleo.
     */
    private void clientPoint(
        ClusterLayout layout,
        int groupIndex,
        float x01,
        float y01,
        double[] centerBuf,
        double[] out
    ) {
        groupCenter(layout, groupIndex, centerBuf);

        double angle = clamp01(x01) * Math.PI * 2.0;

        double radial = 0.18 + clamp01(y01) * 0.82;

        double distance = radial * layout.spread;

        out[0] = centerBuf[0] + Math.cos(angle) * distance;
        out[1] = centerBuf[1] + Math.sin(angle) * distance;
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

        int groupCount = resolveGroupCount(sesiones);

        if (maxId < 0 || groupCount <= 0) {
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

        double hitRadius = Math.max(
            5.0,
            layout.baseRadius + 2.0
        );

        double bestDistSq = hitRadius * hitRadius;

        int bestId = -1;

        double[] center = new double[2];
        double[] point = new double[2];

        for (int id = 0; id <= maxId; id++) {
            if (sockets[id] == null) {
                continue;
            }

            int group = clientGroupIndex(
                id,
                tamMaxGrupo,
                groupCount
            );

            if (group < 0) {
                continue;
            }

            clientPoint(
                layout,
                group,
                clamp01(xs[id]),
                clamp01(ys[id]),
                center,
                point
            );

            double dx = px - point[0];
            double dy = py - point[1];

            double distSq = dx * dx + dy * dy;

            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                bestId = id;
            }
        }

        return bestId;
    }

    private void drawHub(
        Graphics2D g2,
        double x,
        double y,
        double radius,
        int groupIndex,
        int clientCount
    ) {
        Graphics2D hub = (Graphics2D) g2.create();

        try {
            hub.setComposite(
                AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER,
                    HUB_ALPHA
                )
            );

            hub.setColor(Palette.SECONDARY_COLOR);
            hub.setStroke(new BasicStroke(0.8f));

            // Núcleo.
            hub.setColor(Palette.PRIMARY_COLOR);

            hub.fillOval(
                (int) Math.round(x - radius),
                (int) Math.round(y - radius),
                (int) Math.round(radius * 2.0),
                (int) Math.round(radius * 2.0)
            );

            // Marcas de referencia.
            int tick = (int) Math.max(2, radius * 2.5);

            hub.drawLine(
                (int) x - tick,
                (int) y,
                (int) x + tick,
                (int) y
            );

            hub.drawLine(
                (int) x,
                (int) y - tick,
                (int) x,
                (int) y + tick
            );

            // Etiqueta del grupo solo cuando hay espacio suficiente.
            if (radius >= 5.0) {
                hub.setFont(Palette.FONT_BODY);

                hub.drawString(
                    String.format("G%02d", groupIndex),
                    (int) (x + radius * 2.5),
                    (int) (y - radius * 1.5)
                );
            }

        } finally {
            hub.dispose();
        }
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

            if (sockets == null) {
                hoveredClientId = -1;
                selectedClientId = -1;
            } else {
                if (hoveredClientId > maxId
                    || (hoveredClientId >= 0
                    && sockets[hoveredClientId] == null)) {
                    hoveredClientId = -1;
                }

                if (selectedClientId > maxId
                    || (selectedClientId >= 0
                    && sockets[selectedClientId] == null)) {
                    selectedClientId = -1;
                }
            }

            int groupCount = resolveGroupCount(sesiones);

            int statusY = content.y + content.height - 2;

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

            double[] center = new double[2];
            double[] point = new double[2];

            int activeClients = 0;

            /*
             * Primero dibujamos los núcleos de los grupos.
             */
            for (int group = 0; group < groupCount; group++) {
                groupCenter(layout, group, center);

                int groupClients = 0;

                int firstId = group * tamMaxGrupo;
                int lastId = Math.min(
                    firstId + tamMaxGrupo,
                    maxId + 1
                );

                for (int id = firstId; id < lastId; id++) {
                    if (sockets != null && sockets[id] != null) {
                        groupClients++;
                    }
                }

                drawHub(
                    g2,
                    center[0],
                    center[1],
                    layout.baseRadius * 1.5,
                    group,
                    groupClients
                );
            }

            /*
             * Después dibujamos las conexiones y los nodos.
             */
            if (sockets != null && xs != null && ys != null && maxId >= 0) {

                for (int group = 0; group < groupCount; group++) {

                    groupCenter(layout, group, center);

                    int firstId = group * tamMaxGrupo;
                    int lastId = Math.min(
                        firstId + tamMaxGrupo,
                        maxId + 1
                    );

                    ArrayList<ClientNode> nodes = new ArrayList<>();

                    /*
                     * Recogemos los clientes activos del grupo.
                     */
                    for (int id = firstId; id < lastId; id++) {
                        if (sockets[id] == null) {
                            continue;
                        }

                        float x = clamp01(xs[id]);
                        float y = clamp01(ys[id]);

                        clientPoint(
                            layout,
                            group,
                            x,
                            y,
                            center,
                            point
                        );

                        double angle = x * Math.PI * 2.0;

                        nodes.add(
                            new ClientNode(
                                id,
                                point[0],
                                point[1],
                                angle
                            )
                        );

                        activeClients++;
                    }

                    /*
                     * Conexiones radiales: cliente -> núcleo.
                     */
                    Graphics2D links = (Graphics2D) g2.create();

                    try {
                        links.setComposite(
                            AlphaComposite.getInstance(
                                AlphaComposite.SRC_OVER,
                                LINK_ALPHA
                            )
                        );

                        links.setColor(Palette.SECONDARY_COLOR);
                        links.setStroke(new BasicStroke(0.7f));

                        for (ClientNode node : nodes) {
                            links.drawLine(
                                (int) Math.round(center[0]),
                                (int) Math.round(center[1]),
                                (int) Math.round(node.x),
                                (int) Math.round(node.y)
                            );
                        }

                    } finally {
                        links.dispose();
                    }

                    /*
                     * Conexiones secundarias:
                     * ordenamos los clientes por ángulo y conectamos
                     * vecinos de la constelación.
                     */
                    nodes.sort(
                        Comparator.comparingDouble(ClientNode::angle)
                    );

                    Graphics2D secondary = (Graphics2D) g2.create();

                    try {
                        secondary.setComposite(
                            AlphaComposite.getInstance(
                                AlphaComposite.SRC_OVER,
                                SECONDARY_LINK_ALPHA
                            )
                        );

                        secondary.setColor(Palette.PRIMARY_COLOR);
                        secondary.setStroke(new BasicStroke(0.65f));

                        if (nodes.size() > 2) {
                            for (int i = 0; i < nodes.size(); i++) {
                                ClientNode a = nodes.get(i);
                                ClientNode b = nodes.get(
                                    (i + 1) % nodes.size()
                                );

                                secondary.drawLine(
                                    (int) Math.round(a.x),
                                    (int) Math.round(a.y),
                                    (int) Math.round(b.x),
                                    (int) Math.round(b.y)
                                );
                            }
                        }

                    } finally {
                        secondary.dispose();
                    }

                    /*
                     * Finalmente dibujamos los clientes.
                     */
                    for (ClientNode node : nodes) {
                        int id = node.id;

                        boolean focused =
                            id == hoveredClientId
                            || id == selectedClientId;

                        double radius = focused
                            ? Math.max(2.5, layout.baseRadius * 1.65)
                            : layout.baseRadius;

                        Graphics2D dot = (Graphics2D) g2.create();

                        try {
                            dot.setColor(
                                focused
                                    ? Palette.PRIMARY_COLOR
                                    : Palette.SECONDARY_COLOR
                            );

                            dot.fillOval(
                                (int) Math.round(node.x - radius),
                                (int) Math.round(node.y - radius),
                                (int) Math.round(radius * 2.0),
                                (int) Math.round(radius * 2.0)
                            );

                            // Individual client outline
                            dot.setColor(Palette.PRIMARY_COLOR);
                            dot.setStroke(new BasicStroke(focused ? 1.3f : 0.8f));

                            dot.drawOval(
                                (int) Math.round(node.x - radius),
                                (int) Math.round(node.y - radius),
                                (int) Math.round(radius * 2.0),
                                (int) Math.round(radius * 2.0)
                            );

                        } finally {
                            dot.dispose();
                        }
                    }
                }
            }

            /*
             * Información del cliente seleccionado o bajo el cursor.
             */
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
                int group = clientGroupIndex(
                    inspectId,
                    tamMaxGrupo,
                    groupCount
                );

                status = String.format(
                    "ID:%03d  G:%02d  X:%.2f Y:%.2f  |  CLI:%d",
                    inspectId,
                    Math.max(0, group),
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

    private record ClientNode(
        int id,
        double x,
        double y,
        double angle
    ) {}

    private record ClusterLayout(
        double centerX,
        double centerY,
        double radiusX,
        double radiusY,
        double spread,
        double baseRadius,
        int groupCount
    ) {}
}
