package ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

public class ServerUI extends JFrame {
    private final JPanel rootPanel = new JPanel(null);
    private final ModulePanel mapPanel = new ModulePanel("SECTOR.MAP");
    private final ModulePanel telemetryPanel = new ModulePanel("NODE.TELEMETRY");
    private final ModulePanel groupsPanel = new ModulePanel("GROUP.MATRIX");
    private final ModulePanel targetPanel = new ModulePanel("TARGET.PROBE");
    private final ModulePanel logPanel = new ModulePanel("EVENT.STREAM");
    private final JTextField commandField = new JTextField();

    public ServerUI() {
        super("CRT TELEMETRY // SERVER CONTROL");
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1024, 680));
        setSize(1280, 800);
        setLocationRelativeTo(null);

        rootPanel.setBackground(Palette.BG_DARK);
        setContentPane(rootPanel);

        configureCommandField();

        rootPanel.add(mapPanel);
        rootPanel.add(telemetryPanel);
        rootPanel.add(groupsPanel);
        rootPanel.add(targetPanel);
        rootPanel.add(logPanel);
        rootPanel.add(commandField);

        layoutModules();
        rootPanel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                layoutModules();
            }
        });
    }

    private void configureCommandField() {
        commandField.setBackground(Palette.BG_ELEVATED);
        commandField.setForeground(Palette.AMBER_PRIMARY);
        commandField.setCaretColor(Palette.AMBER_PRIMARY);
        commandField.setFont(Palette.FONT_BODY);
        commandField.setBorder(BorderFactory.createLineBorder(Palette.AMBER_PRIMARY, 1));
    }

    private void layoutModules() {
        int w = rootPanel.getWidth();
        int h = rootPanel.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        int gap = 8;
        int cmdHeight = 28;
        int usableH = h - cmdHeight - gap * 4;
        if (usableH < 120) {
            return;
        }

        int smallH = (usableH - gap * 2) / 3;

        int y1 = gap;
        int y2 = y1 + smallH + gap;
        int bottomY = y2 + smallH + gap;
        int bottomH = (gap + usableH) - bottomY;

        int mapH = smallH * 2 + gap;

        int leftW = (int) ((w - gap * 3) * 0.68);
        int rightW = (w - gap * 3) - leftW;
        int rightX = gap * 2 + leftW;

        // Izquierda: mapa = 2 paneles pequenos + gap; log = misma altura que el panel inferior derecho
        mapPanel.setBounds(gap, y1, leftW, mapH);
        logPanel.setBounds(gap, bottomY, leftW, bottomH);

        // Derecha: 3 paneles apilados ocupando exactamente usableH
        telemetryPanel.setBounds(rightX, y1, rightW, smallH);
        groupsPanel.setBounds(rightX, y2, rightW, smallH);
        targetPanel.setBounds(rightX, bottomY, rightW, bottomH);

        int cmdY = bottomY + bottomH + gap;
        commandField.setBounds(gap, cmdY, w - gap * 2, cmdHeight);
    }

    public void tickMockData(int tickCount) {
        //mapPanel.setPreviewLine("Tick " + tickCount + " -> posiciones activas y cuadrante");
        //telemetryPanel.setPreviewLine("Clientes: " + (12 + (tickCount % 7)) + " | RTT: " + (18 + (tickCount % 14)) + " ms");
        //groupsPanel.setPreviewLine("G0: " + (4 + tickCount % 3) + " | G1: " + (5 + tickCount % 4) + " | G2: " + (3 + tickCount % 2));
        //targetPanel.setPreviewLine("Objetivo: #" + ((tickCount % 15) + 1) + " | Puerto UDP: 5000");
        //logPanel.setPreviewLine("[TCP/UDP] #" + tickCount + " traza filtrada correcta");
        rootPanel.repaint();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ServerUI ui = new ServerUI();
            ui.setVisible(true);

            final int[] tick = {0};
            new Timer(200, e -> ui.tickMockData(++tick[0])).start();
        });
    }
}