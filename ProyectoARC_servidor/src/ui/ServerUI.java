package ui;

import java.awt.Dimension;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public class ServerUI extends JFrame {

    public enum Slot {
        MAIN,
        BOT,
        SIDE_1,
        SIDE_2,
        SIDE_3
    }

    private final JPanel rootPanel = new JPanel(null);
    private final ModuleSlot mainSlot = new ModuleSlot();
    private final ModuleSlot botSlot = new ModuleSlot();
    private final ModuleSlot side1Slot = new ModuleSlot();
    private final ModuleSlot side2Slot = new ModuleSlot();
    private final ModuleSlot side3Slot = new ModuleSlot();
    private final JTextField commandField = new JTextField();

    public ServerUI() {
        super("CRT TELEMETRY // SERVER CONTROL");
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 800);
        setLocationRelativeTo(null);

        rootPanel.setBackground(Palette.BG_DARK);
        setContentPane(rootPanel);

        configureCommandField();
        initDefaultSlots();

        rootPanel.add(mainSlot);
        rootPanel.add(botSlot);
        rootPanel.add(side1Slot);
        rootPanel.add(side2Slot);
        rootPanel.add(side3Slot);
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

    private void initDefaultSlots() {
        mainSlot.setView(new ModulePanel("SECTOR.MAP"));
        botSlot.setView(new ModulePanel("EVENT.STREAM"));
        side1Slot.setView(new ModulePanel("NODE.TELEMETRY"));
        side2Slot.setView(new ModulePanel("GROUP.MATRIX"));
        side3Slot.setView(new ModulePanel("TARGET.PROBE"));
    }

    public void setSlotView(Slot slot, ModulePanel panel) {
        slotFor(slot).setView(panel);
    }

    public ModulePanel getSlotView(Slot slot) {
        return slotFor(slot).getView();
    }

    // Ni idea lo q hace
    public <T extends ModulePanel> void configureActiveView(Slot slot, Class<T> type, Consumer<T> configurator) {
        ModulePanel current = getSlotView(slot);
        if (type.isInstance(current)) {
            configurator.accept(type.cast(current));
            current.repaint();
        }
    }

    public void repaintActiveViews() {
        for (Slot slot : Slot.values()) {
            ModulePanel active = getSlotView(slot);
            if (active != null) {
                active.repaint();
            }
        }
    }

    private ModuleSlot slotFor(Slot slot) {
        return switch (slot) {
            case MAIN -> mainSlot;
            case BOT -> botSlot;
            case SIDE_1 -> side1Slot;
            case SIDE_2 -> side2Slot;
            case SIDE_3 -> side3Slot;
        };
    }

    private void layoutModules() {
        int w = getWidth();
        int h = getHeight();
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
        mainSlot.setBounds(gap, y1, leftW, mapH);
        botSlot.setBounds(gap, bottomY, leftW, bottomH);

        // Derecha: 3 paneles apilados ocupando exactamente usableH
        side1Slot.setBounds(rightX, y1, rightW, smallH);
        side2Slot.setBounds(rightX, y2, rightW, smallH);
        side3Slot.setBounds(rightX, bottomY, rightW, bottomH);

        int cmdY = bottomY + bottomH + gap;
        commandField.setBounds(gap, cmdY, w - gap * 2, cmdHeight);
    }

    public void tickMockData(int tickCount) {
        repaintActiveViews();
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