package ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.JPanel;

class ModulePanel extends JPanel {
    private static final int HEADER_PAD_Y = 4;
    private static final int BODY_PADDING = 8;

    private final String title;

    ModulePanel(String title) {
        this.title = title;
        setLayout(null);
        setBackground(Palette.BG_COLOR);
        setOpaque(true);
    }

    protected ModulePanel copyState() {
        return new ModulePanel(this.title);
    }

    protected String getTitle() {
        return title;
    }

    protected int getHeaderHeight() {
        FontMetrics fm = getFontMetrics(Palette.FONT_TITLE);
        return fm.getHeight() + HEADER_PAD_Y * 2;
    }

    protected Rectangle getContentBounds() {
        int w = getWidth();
        int h = getHeight();
        int headerH = getHeaderHeight();
        int x = BODY_PADDING;
        int y = headerH + BODY_PADDING;
        int cw = Math.max(0, w - BODY_PADDING * 2);
        int ch = Math.max(0, h - y - BODY_PADDING);
        return new Rectangle(x, y, cw, ch);
    }

    public void onSampleTick() {}

    public void onUiTick() {
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (w <= 2 || h <= 2) {
                return;
            }

            g2.setFont(Palette.FONT_TITLE);
            FontMetrics fm = g2.getFontMetrics();
            int headerH = fm.getHeight() + HEADER_PAD_Y * 2;

            g2.setColor(Palette.BG_SECONDARY_COLOR);
            g2.fillRect(0, 0, w, headerH);

            g2.setColor(Palette.SECONDARY_COLOR);
            g2.setStroke(new BasicStroke(1f));
            g2.drawRect(0, 0, w - 1, headerH);
            g2.drawRect(0, headerH, w - 1, Math.max(0, h - headerH - 1));

            g2.setColor(Palette.PRIMARY_COLOR);
            g2.drawString(title, 10, HEADER_PAD_Y + fm.getAscent());
        } finally {
            g2.dispose();
        }
    }
}