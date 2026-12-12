package ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.Collections;
import java.util.List;
import proyectoarc_servidor.Servidor;
public class GroupGridPanel extends ModulePanel {

    private static final int MAX_SUPPORTED_GROUPS = 1000;
    private static final double MIN_RX = 2.0;
    private static final double MAX_RX = 18.0;
    private static final double HEIGHT_TO_WIDTH_RATIO = 1.9; 
    private static final double BODY_HALF_RATIO = 0.58;
    private static final double PROPORTIONAL_MIN_RX = 5.5;
    private static final double RING_THICKNESS = 4.5;

    private final Servidor server;
    private final Path2D.Double crystalPath = new Path2D.Double();
    private final Path2D.Double innerCrystalPath = new Path2D.Double();

    private int hoveredGroup = -1;
    private int selectedGroup = -1;

    public GroupGridPanel(Servidor server) {
        super("GROUP.GRID");
        this.server = server;
        installMouseListeners();
    }

    private void installMouseListeners() {
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int hit = findGroupAt(e.getX(), e.getY());
                if (hit != hoveredGroup) {
                    hoveredGroup = hit;
                    repaint();
                }
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent e) {
                if (hoveredGroup != -1) {
                    hoveredGroup = -1;
                    repaint();
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                int hit = findGroupAt(e.getX(), e.getY());
                selectedGroup = (hit == selectedGroup) ? -1 : hit;
                repaint();
            }
        });
    }

    @Override
    protected ModulePanel copyState() {
        GroupGridPanel copy = new GroupGridPanel(this.server);
        copy.selectedGroup = this.selectedGroup;
        return copy;
    }

    private List<Integer> fetchGroups() {
        if (server == null) {
            return Collections.emptyList();
        }
        List<Integer> raw = server.getOcupacion();
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        return (raw.size() <= MAX_SUPPORTED_GROUPS) ? raw : raw.subList(0, MAX_SUPPORTED_GROUPS);
    }

    private CrystalGridSpec computeGrid(Rectangle gridArea, int count) {
        if (gridArea.width <= 4 || gridArea.height <= 4 || count <= 0) {
            return null;
        }

        double bestRx = MIN_RX;
        double bestRy = bestRx * HEIGHT_TO_WIDTH_RATIO;
        double bestBodyHalf = bestRy * BODY_HALF_RATIO;
        double bestStepY = bestRy + bestBodyHalf;
        int bestCols = 1;

        double[] probeCenter = new double[2];

        for (double rx = MAX_RX; rx >= MIN_RX; rx -= 0.5) {
            double ry = rx * HEIGHT_TO_WIDTH_RATIO;
            double bodyHalf = ry * BODY_HALF_RATIO;
            double stepX = 2.0 * rx;
            double stepY = ry + bodyHalf;

            int cols = Math.max(1, (int) Math.floor((gridArea.width - rx) / stepX));
            CrystalGridSpec candidate = new CrystalGridSpec(rx, ry, bodyHalf, stepY, cols, gridArea.x, gridArea.y);

            bestRx = rx;
            bestRy = ry;
            bestBodyHalf = bodyHalf;
            bestStepY = stepY;
            bestCols = cols;

            if (allGroupsFit(candidate, count, gridArea, probeCenter)) {
                return candidate;
            }
        }

        return new CrystalGridSpec(bestRx, bestRy, bestBodyHalf, bestStepY, bestCols, gridArea.x, gridArea.y);
    }

    private boolean allGroupsFit(CrystalGridSpec spec, int count, Rectangle gridArea, double[] outCenter) {
        double maxBottom = gridArea.y + gridArea.height + 0.5;
        double maxRight = gridArea.x + gridArea.width + 0.5;

        for (int i = 0; i < count; i++) {
            centerForIndex(spec, i, outCenter);
            if (outCenter[0] + spec.rx > maxRight || outCenter[1] + spec.ry > maxBottom) {
                return false;
            }
        }
        return true;
    }

    private void centerForIndex(CrystalGridSpec spec, int index, double[] outCenter) {
        int row = index / spec.cols;
        int col = index % spec.cols;
        double stepX = 2.0 * spec.rx;
        double rowShiftX = (row % 2 == 1) ? spec.rx : 0.0;

        outCenter[0] = spec.originX + spec.rx + rowShiftX + col * stepX;
        outCenter[1] = spec.originY + spec.ry + row * spec.stepY;
    }

    private void buildCrystal(Path2D.Double path, double cx, double cy, double rx, double topY, double bottomY, double bodyHalf) {
        path.reset();
        path.moveTo(cx, cy - topY);
        path.lineTo(cx + rx, cy - bodyHalf);
        path.lineTo(cx + rx, cy + bodyHalf);
        path.lineTo(cx, cy + bottomY);
        path.lineTo(cx - rx, cy + bodyHalf);
        path.lineTo(cx - rx, cy - bodyHalf);
        path.closePath();
    }

    private int findGroupAt(int px, int py) {
        List<Integer> groups = fetchGroups();
        if (groups.isEmpty()) {
            return -1;
        }

        Rectangle content = getContentBounds();
        int footerH = getFontMetrics(Palette.FONT_BODY).getHeight() + 6;
        Rectangle gridArea = new Rectangle(
            content.x,
            content.y,
            content.width,
            Math.max(0, content.height - footerH)
        );

        CrystalGridSpec spec = computeGrid(gridArea, groups.size());
        if (spec == null) {
            return -1;
        }

        double maxBottom = gridArea.y + gridArea.height + 0.5;
        double[] center = new double[2];

        for (int i = 0; i < groups.size(); i++) {
            centerForIndex(spec, i, center);
            if (center[1] + spec.ry > maxBottom) {
                break;
            }
            if (Math.abs(px - center[0]) <= spec.rx && Math.abs(py - center[1]) <= spec.ry) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Rectangle content = getContentBounds();
        if (content.width <= 8 || content.height <= 8) {
            return;
        }

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Palette.FONT_BODY);
            FontMetrics fm = g2.getFontMetrics();

            int footerH = fm.getHeight() + 6;
            Rectangle gridArea = new Rectangle(
                content.x,
                content.y,
                content.width,
                Math.max(8, content.height - footerH)
            );

            List<Integer> groups = fetchGroups();
            int maxGrupo = (server != null) ? Math.max(1, server.getTamMaxGrupo()) : 1;
            int totalClientes = (server != null) ? server.getCantidadClientes() : 0;

            CrystalGridSpec spec = computeGrid(gridArea, groups.size());
            if (spec != null) {
                boolean proportional = spec.rx >= PROPORTIONAL_MIN_RX;
                double maxBottom = gridArea.y + gridArea.height + 0.5;
                double[] center = new double[2];
                float baseStrokeWidth = (spec.rx >= 4.0) ? 1.0f : 0.75f;
                g2.setStroke(new BasicStroke(baseStrokeWidth));

                // Pendiente de la diagonal entre punta (0, -ry) y lateral (rx, -bodyHalf)
                double slope = (spec.rx > 0.0) ? Math.max(0.0, (spec.ry - spec.bodyHalf) / spec.rx) : 0.0;
                double diagHypot = Math.hypot(1.0, slope);

                for (int i = 0; i < groups.size(); i++) {
                    centerForIndex(spec, i, center);
                    if (center[1] + spec.ry > maxBottom) {
                        break;
                    }

                    double cx = center[0];
                    double cy = center[1];
                    int ocupados = Math.max(0, groups.get(i));
                    double ratio = Math.min(1.0, (double) ocupados / maxGrupo);
                    boolean focused = (i == hoveredGroup) || (i == selectedGroup);

                    buildCrystal(crystalPath, cx, cy, spec.rx, spec.ry, spec.ry, spec.bodyHalf);

                    g2.setColor(Palette.BG_COLOR);
                    g2.fill(crystalPath);

                    if (ratio > 0.0) {
                        g2.setColor(Palette.SECONDARY_COLOR);
                        if (proportional && ratio < 1.0) {
                            Shape oldClip = g2.getClip();
                            double totalH = 2.0 * spec.ry;
                            double fillH = totalH * ratio;
                            double clipTop = (cy + spec.ry) - fillH;
                            Area clipArea = new Area(oldClip != null ? oldClip : gridArea);
                            clipArea.intersect(new Area(new Rectangle2D.Double(
                                cx - spec.rx - 1.0,
                                clipTop,
                                2.0 * spec.rx + 2.0,
                                fillH + 1.0
                            )));
                            g2.setClip(clipArea);
                            g2.fill(crystalPath);
                            g2.setClip(oldClip);
                        } else {
                            g2.fill(crystalPath);
                        }
                    }

                    double d = Math.min(RING_THICKNESS, spec.rx * 0.28);
                    double innerRx = spec.rx - d;
                    // Desplazamiento perpendicular d en la diagonal -> vertical d * hypot(1, slope)
                    double vertOffset = d * diagHypot * 1.30;
                    double innerTopY = spec.ry - vertOffset;
                    double innerBottomY = spec.ry - vertOffset;
                    double innerBodyHalf = Math.max(0.0, innerTopY - slope * innerRx);
                    boolean hasInner = d >= 1.0 && innerRx >= 1.2 && innerTopY > innerBodyHalf + 1.0;

                    if (hasInner) {
                        buildCrystal(innerCrystalPath, cx, cy, innerRx, innerTopY, innerBottomY, innerBodyHalf);

                        if (focused) {
                            Area ringArea = new Area(crystalPath);
                            ringArea.subtract(new Area(innerCrystalPath));
                            g2.setColor(Palette.PRIMARY_COLOR);
                            g2.fill(ringArea);
                        }
                    } else if (focused) {
                        g2.setColor(Palette.PRIMARY_COLOR);
                        g2.fill(crystalPath);
                    }

                    g2.setColor(Palette.PRIMARY_COLOR);
                    g2.draw(crystalPath);
                    if (hasInner) {
                        g2.draw(innerCrystalPath);
                    }
                }
            }

            int statusY = content.y + content.height - 2;
            int focusIdx = (hoveredGroup >= 0 && hoveredGroup < groups.size())
                ? hoveredGroup
                : ((selectedGroup >= 0 && selectedGroup < groups.size()) ? selectedGroup : -1);

            int ocupadosEnGrupos = 0;
            for (int ocup : groups) {
                ocupadosEnGrupos += Math.max(0, ocup);
            }
            int capacidadGrupos = groups.size() * maxGrupo;
            int avgPct = (capacidadGrupos > 0)
                ? (int) Math.round((ocupadosEnGrupos * 100.0) / capacidadGrupos)
                : 0;

            String status;
            if (focusIdx >= 0) {
                int ocupGrupo = Math.max(0, groups.get(focusIdx));
                int grpPct = (maxGrupo > 0)
                    ? (int) Math.round((ocupGrupo * 100.0) / maxGrupo)
                    : 0;
                status = String.format("G%03d: %d/%d (%d%%)  |  CLI:%d", focusIdx, ocupGrupo, maxGrupo, grpPct, totalClientes);
            } else {
                status = String.format("GRP:%d  MAX:%d  AVG:%d%%  |  CLI:%d", groups.size(), maxGrupo, avgPct, totalClientes);
            }
            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(status, content.x, statusY);
        } finally {
            g2.dispose();
        }
    }

    private record CrystalGridSpec(
        double rx,
        double ry,
        double bodyHalf,
        double stepY,
        int cols,
        int originX,
        int originY
    ) {}
}