package ui;

import proyectoarc_servidor.EventHandler;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.FontMetrics;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.util.List;

public class EventPanel extends ModulePanel {

    private String filter = "";
    private int scrollOffset = 0; // 0 = pegado al final (mas reciente); > 0 = lineas subidas hacia atras

    public EventPanel() {
        this("EVENT.STREAM");
    }

    public EventPanel(String title) {
        super(title);
        addMouseWheelListener(new MouseWheelListener() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int notches = e.getWheelRotation();
                if (notches == 0) {
                    return;
                }
                // Rueda hacia arriba -> notches < 0 -> subir en el log (aumentar scrollOffset)
                // Rueda hacia abajo -> notches > 0 -> bajar hacia lo reciente (disminuir scrollOffset)
                setScrollOffset(scrollOffset - notches * 3);
            }
        });
    }
    
    @Override
    protected ModulePanel copyState() {
        EventPanel copy = new EventPanel(getTitle());
        copy.setFilter(this.filter);
        copy.setScrollOffset(this.scrollOffset);
        return copy;
    }

    public String getFilter() {
        return filter;
    }

    public void setFilter(String filter) {
        this.filter = (filter == null) ? "" : filter;
        this.scrollOffset = 0;
        repaint();
    }

    public void setScrollOffset(int offset) {
        this.scrollOffset = Math.max(0, offset);
        repaint();
    }

    public void scrollToBottom() {
        this.scrollOffset = 0;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Rectangle area = getContentBounds();
        if (area.width <= 0 || area.height <= 0) {
            return;
        }

        List<String> matching = EventHandler.filter(filter);
        int total = matching.size();

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Palette.FONT_BODY);
            FontMetrics fm = g2.getFontMetrics();
            int lineH = Math.max(1, fm.getHeight());
            int visibleLines = Math.max(1, area.height / lineH);

            int maxOffset = Math.max(0, total - visibleLines);
            if (scrollOffset > maxOffset) {
                scrollOffset = maxOffset;
            }

            int endIdx = Math.max(0, total - scrollOffset);
            int startIdx = Math.max(0, endIdx - visibleLines);

            // Dejamos un pequeño hueco a la derecha por si hay barra de scroll
            int textMaxW = (maxOffset > 0) ? Math.max(0, area.width - 10) : area.width;

            g2.setColor(Palette.PRIMARY_COLOR);
            int y = area.y + fm.getAscent();

            for (int i = startIdx; i < endIdx; i++) {
                String line = matching.get(i);
                if (fm.stringWidth(line) > textMaxW && textMaxW > 12) {
                    line = truncateWithEllipsis(line, fm, textMaxW);
                }
                g2.drawString(line, area.x, y);
                y += lineH;
            }

            // Indicador minimalista de scroll si hay mas lineas de las que caben
            if (maxOffset > 0) {
                int trackX = area.x + area.width - 4;
                int trackY = area.y;
                int trackH = visibleLines * lineH;

                g2.setColor(Palette.SECONDARY_COLOR);
                g2.drawLine(trackX, trackY, trackX, trackY + trackH);

                int thumbH = Math.max(8, (int) ((visibleLines / (double) total) * trackH));
                int scrollableTrack = Math.max(0, trackH - thumbH);
                // Cuando scrollOffset == 0 esta abajo del todo; cuando scrollOffset == maxOffset esta arriba
                double progressFromTop = 1.0 - (scrollOffset / (double) maxOffset);
                int thumbY = trackY + (int) Math.round(progressFromTop * scrollableTrack);

                g2.setColor(Palette.PRIMARY_COLOR);
                g2.fillRect(trackX - 1, thumbY, 3, thumbH);
            }
        } finally {
            g2.dispose();
        }
    }

    private String truncateWithEllipsis(String text, FontMetrics fm, int maxWidth) {
        String ellipsis = "...";
        int ellipsisW = fm.stringWidth(ellipsis);
        if (ellipsisW >= maxWidth) {
            return "";
        }
        int end = text.length();
        while (end > 0 && fm.stringWidth(text.substring(0, end)) + ellipsisW > maxWidth) {
            end--;
        }
        return text.substring(0, end) + ellipsis;
    }
}