package ui;

import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.Collections;
import java.util.List;
import proyectoarc_servidor.Servidor;

public class ServerInfoPanel extends ModulePanel {

    private final Servidor server;

    public ServerInfoPanel(Servidor server) {
        super("SERVER.INFO");
        this.server = server;
    }

    @Override
    protected ModulePanel copyState() {
        return new ServerInfoPanel(this.server);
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
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Palette.FONT_BODY);

            FontMetrics fm = g2.getFontMetrics();
            int lineH = fm.getHeight() + 4;

            int clientes = (server != null) ? server.getCantidadClientes() : 0;
            int maxGrupo = (server != null) ? server.getTamMaxGrupo() : 0;
            List<Integer> grupos = (server != null)
                    ? server.getOcupacion() : Collections.emptyList();
            int iniciadas = (server != null)
                    ? server.totalSimulacionesIniciadas() : 0;

            List<String> ips = (server != null)
                    ? server.getConnectedIPs() : Collections.emptyList();

            int pctSim = (clientes > 0)
                    ? Math.round((iniciadas * 100.0f) / clientes) : 0;

            long throughput = server.getThroughput();
            int x = content.x;
            int y = content.y + fm.getAscent();
            int maxY = content.y + content.height;

            g2.setColor(Palette.PRIMARY_COLOR);

            if (y <= maxY) {
                g2.drawString(String.format("CLIENTS : %d", clientes), x, y);
                y += lineH;
            }
            if (y <= maxY) {
                g2.drawString(String.format("GRP MAX : %d", maxGrupo), x, y);
                y += lineH;
            }
            if (y <= maxY) {
                g2.drawString(String.format("GROUPS  : %d", grupos.size()), x, y);
                y += lineH;
            }
            if (y <= maxY) {
                g2.drawString(String.format("SIM RUN : %d/%d (%d%%)", iniciadas, clientes, pctSim), x, y);
                y += lineH;
            }

            if (y <= maxY) {
                g2.drawString(String.format("THRPUT : %d/s", throughput), x, y);
                y += lineH;
            }

            // Apartado de IPs conectadas
            y += lineH / 2;

            if (y <= maxY) {
                g2.drawString("CONNECTED IPS :", x, y);
                y += lineH;
            }

            for (String ip : ips) {
                if (y > maxY) {
                    break;
                }

                g2.drawString("> " + ip, x, y);
                y += lineH;
            }

            if (ips.isEmpty() && y <= maxY) {
                g2.drawString("> NONE", x, y);
            }

        } finally {
            g2.dispose();
        }
    }
}