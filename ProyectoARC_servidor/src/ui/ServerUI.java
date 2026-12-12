package ui;

import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;
import ui.ServerUI.SlotType;
import proyectoarc_servidor.EventHandler;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.text.html.HTML.Tag;
import javax.swing.Timer;
import java.util.ArrayList;
import java.util.List;

public class ServerUI extends JFrame {

    public enum SlotType {
        MAIN,
        BOT,
        SIDE1,
        SIDE2,
        SIDE3
    }
    public enum ModuleType {
        EVENT_STREAM,
        LATENCY_GRAPH,
        SERVER_INFO,
        GROUP_GRID,
        VIEW_LINE,
        VIEW_POLAR,
        VIEW_CLUSTER,
        VIEW_PLANE,
        VIEW_SPHERE
    }

    private Servidor server;

    private final Timer refreshTimer;
    private final Timer sampleTimer;
    public static final int SAMPLE_INTERVAL_MS = 250;
    public static final int SAMPLE_AMOUNT = 250;
    public static final int UI_REFRESH_MS = 250;

    private static final String CMD_PREFIX = " >> ";

    private final JPanel rootPanel = new JPanel(null);
    private final Slot mainSlot = new Slot();
    private final Slot botSlot = new Slot();
    private final Slot side1Slot = new Slot();
    private final Slot side2Slot = new Slot();
    private final Slot side3Slot = new Slot();
    private final JTextField commandField = new JTextField();

    private final List<String> commandHistory = new ArrayList<>();
    private int historyIndex = -1;
    private String commandDraft = "";
    public ServerUI(Servidor server) {
        this.server = server;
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

        // Timer for sampling 
        sampleTimer = new Timer(SAMPLE_INTERVAL_MS, e -> {
            for (SlotType slot : SlotType.values()) {
                configureActiveView(slot, LatencyGraphPanel.class, LatencyGraphPanel::recordSample);
            }
        });
        sampleTimer.setInitialDelay(SAMPLE_INTERVAL_MS);
        sampleTimer.start();

        // Timer for UI refresh
        refreshTimer = new Timer(UI_REFRESH_MS, e -> {
            for (SlotType slot : SlotType.values()) {
                ModulePanel active = getSlotView(slot);
                if (active != null) {
                    active.onUiTick();
                }
            }
        });
        refreshTimer.setInitialDelay(UI_REFRESH_MS);
        refreshTimer.start();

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
        commandField.setText(CMD_PREFIX);
        commandField.setCaretPosition(CMD_PREFIX.length());

        commandField.addCaretListener(e -> {
            int target = Math.min(CMD_PREFIX.length(), commandField.getText().length());
            if (commandField.getCaretPosition() < target) {
                commandField.setCaretPosition(target);
            }
        });

        commandField.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                int code = e.getKeyCode();

                if (code == java.awt.event.KeyEvent.VK_BACK_SPACE
                        && commandField.getCaretPosition() <= CMD_PREFIX.length()) {
                    e.consume();
                } else if (code == java.awt.event.KeyEvent.VK_UP) {
                    if (commandHistory.isEmpty()) {
                        e.consume();
                        return;
                    }
                    if (historyIndex == -1) {
                        commandDraft = currentCommandInput();
                        historyIndex = commandHistory.size() - 1;
                    } else if (historyIndex > 0) {
                        historyIndex--;
                    }
                    setCommandInput(commandHistory.get(historyIndex));
                    e.consume();
                } else if (code == java.awt.event.KeyEvent.VK_DOWN) {
                    if (historyIndex == -1) {
                        e.consume();
                        return;
                    }
                    if (historyIndex < commandHistory.size() - 1) {
                        historyIndex++;
                        setCommandInput(commandHistory.get(historyIndex));
                    } else {
                        historyIndex = -1;
                        setCommandInput(commandDraft);
                        commandDraft = "";
                    }
                    e.consume();
                } else if (code == java.awt.event.KeyEvent.VK_ENTER) {
                    String raw = commandField.getText();
                    String command = raw.length() >= CMD_PREFIX.length()
                            ? raw.substring(CMD_PREFIX.length()).trim().toLowerCase()
                            : "";
                    if (!command.isEmpty()) {
                        if (commandHistory.isEmpty() || !commandHistory.get(commandHistory.size() - 1).equals(command)) {
                            commandHistory.add(command);
                        }
                        historyIndex = -1;
                        commandDraft = "";
                        processedCommand(command);
                    }
                    commandField.setText(CMD_PREFIX);
                    e.consume();
                }
            }
        });
    }
    private String currentCommandInput() {
        String text = commandField.getText();
        if (text == null || text.length() < CMD_PREFIX.length()) {
            return "";
        }
        return text.substring(CMD_PREFIX.length());
    }

    private void setCommandInput(String text) {
        String safe = (text == null) ? "" : text;
        String full = CMD_PREFIX + safe;
        commandField.setText(full);
        commandField.setCaretPosition(full.length());
    }

    private void initDefaultSlots() {
        mainSlot.setView(new ViewLinePanel(server));
        botSlot.setView(new EventPanel());
        side1Slot.setView(new ServerInfoPanel(server));
        side2Slot.setView(new LatencyGraphPanel(server, SAMPLE_INTERVAL_MS, SAMPLE_AMOUNT));
        side3Slot.setView(new GroupGridPanel(server));
    }

    public void setSlotView(SlotType slot, ModulePanel panel) {
        slotFor(slot).setView(panel);
    }

    public ModulePanel getSlotView(SlotType slot) {
        return slotFor(slot).getView();
    }

    // Ni idea lo q hace
    public <T extends ModulePanel> void configureActiveView(SlotType slot, Class<T> type, Consumer<T> configurator) {
        ModulePanel current = getSlotView(slot);
        if (type.isInstance(current)) {
            configurator.accept(type.cast(current));
            current.repaint();
        }
    }

    public void repaintActiveViews() {
        for (SlotType slot : SlotType.values()) {
            ModulePanel active = getSlotView(slot);
            if (active != null) {
                active.repaint();
            }
        }
    }

    private Slot slotFor(SlotType slot) {
        return switch (slot) {
            case MAIN -> mainSlot;
            case BOT -> botSlot;
            case SIDE1 -> side1Slot;
            case SIDE2 -> side2Slot;
            case SIDE3 -> side3Slot;
        };
    }

    private ModulePanel moduleFor(ModuleType module) {
        return switch (module) {
            case EVENT_STREAM -> new EventPanel();
            case LATENCY_GRAPH -> new LatencyGraphPanel(server, SAMPLE_INTERVAL_MS, SAMPLE_AMOUNT);
            case SERVER_INFO -> new ServerInfoPanel(server);
            case GROUP_GRID -> new GroupGridPanel(server);
            case VIEW_LINE -> new ViewLinePanel(server);
            case VIEW_POLAR -> new ViewPolarPanel(server);
            case VIEW_CLUSTER -> new ViewClusterPanel(server);
            case VIEW_PLANE -> new ViewPlanePanel(server);
            case VIEW_SPHERE -> new ViewSpherePanel(server);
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

    private void processedCommand(String command) {
        ArrayList<String> args = new ArrayList<>();

        for(String arg : command.split(" "))
            args.add(arg);

        switch (args.get(0)) {
            case "show":
                if (args.size() < 3) {
                    EventHandler.append("[CMD][ERR] Usage: show <module> <slot>");
                    break;
                }
                String moduleName = args.get(1).toUpperCase().replace('.', '_');
                String slotName = args.get(2).toUpperCase();
                try {
                    SlotType slotType = SlotType.valueOf(slotName);
                    ModulePanel newModule = moduleFor(ModuleType.valueOf(moduleName));
                    setSlotView(slotType, newModule);
                } catch (IllegalArgumentException e) {
                    EventHandler.append("[CMD][ERR] Invalid slot name: " + slotName);
                }
                EventHandler.append("[CMD] Shown module in slot: " + slotName + " -> " + moduleName);
                break;
            case "swap":
                if (args.size() < 3) {
                    EventHandler.append("[CMD][ERR] Usage: swap <slot> <slot>");
                    break;
                }
                String slot1Name = args.get(1).toUpperCase();
                String slot2Name = args.get(2).toUpperCase();
                if (slot1Name.equals(slot2Name)) {
                    EventHandler.append("[CMD][ERR] Cannot swap the same slot: " + slot1Name);
                    break;
                }
                try {
                    SlotType slot1 = SlotType.valueOf(slot1Name);
                    SlotType slot2 = SlotType.valueOf(slot2Name);
                    ModulePanel module1 = getSlotView(slot1);
                    ModulePanel module2 = getSlotView(slot2);
                    setSlotView(slot1, module2);
                    setSlotView(slot2, module1);
                    EventHandler.append("[CMD] Swapped slots: " + slot1Name + " <-> " + slot2Name);
                } catch (IllegalArgumentException e) {
                    EventHandler.append("[CMD][ERR] Invalid slots names: " + slot1Name + ", " + slot2Name);
                }
                break;
            case "copy":
                if (args.size() < 3) {
                    EventHandler.append("[CMD][ERR] Usage: copy <slot> <slot>");
                    break;
                }
                String sourceSlotName = args.get(1).toUpperCase();
                String targetSlotName = args.get(2).toUpperCase();
                try {
                    SlotType targetSlot = SlotType.valueOf(targetSlotName);
                    ModulePanel sourceModule = getSlotView(SlotType.valueOf(sourceSlotName));
                    setSlotView(targetSlot, sourceModule.copyState());
                    EventHandler.append("[CMD] Copied module: " + sourceSlotName + " -> " + targetSlotName);
                } catch (IllegalArgumentException e) {
                    EventHandler.append("[CMD][ERR] Invalid slots names: " + sourceSlotName + ", " + targetSlotName);
                }
                break;
            case "help":
                String modulesString = "";
                String slotsString = "";
                EventHandler.append("[CMD] Available commands:");
                EventHandler.append("[CMD] show <module> <slot> - Show a module in a slot");
                EventHandler.append("[CMD] swap <slot> <slot> - Swap two slots");
                EventHandler.append("[CMD] copy <slot> <slot> - Copy a module from one slot to another");
                EventHandler.append("[CMD] help - Show this help message");
                EventHandler.append("[CMD] clear - Clear the event log");
                EventHandler.append("[CMD] filter <event> <on/off> - Filter events by type");
                EventHandler.append("[CMD] exit - Exit the application");
                EventHandler.append("[CMD] Available slots:");
                for (SlotType slot : SlotType.values()) {
                    slotsString += slot.name() + " ";
                }
                EventHandler.append("[CMD]   " + slotsString.trim());
                EventHandler.append("[CMD] Available modules:");
                for (ModuleType module : ModuleType.values()) {
                    modulesString += module.name() + " ";
                }
                EventHandler.append("[CMD]   " + modulesString.trim());
                break;
            case "filter":
                if (args.size() < 3) {
                    EventHandler.append("[CMD][ERR] Usage: filter <event> <on/off>");
                    break;
                }
                try {
                if (args.get(2).equalsIgnoreCase("off")) {
                    EventHandler.disable(args.get(1).toUpperCase().replace('.', '_'));
                } else {
                    EventHandler.enable(args.get(1).toUpperCase().replace('.', '_'));
                } 
                } catch (Exception e) {
                    EventHandler.append("[CMD][ERR] No filter recognized");
                }
                break;
            case "kick": {
                if (args.size() < 2 || args.size() > 4) {
                    EventHandler.append("[CMD][ERR] Usage: kick <clientId> | kick <first_client> <last_client> [--ended-sim]");
                    break;
                }

                boolean endedSimulation = false;
                java.util.List<String> posArgs = new java.util.ArrayList<>(args.size());
                for (int i = 1; i < args.size(); i++) {
                    String token = args.get(i);
                    if ("--ended-sim".equalsIgnoreCase(token) || "-e".equalsIgnoreCase(token)) {
                        endedSimulation = true;
                    } else {
                        posArgs.add(token);
                    }
                }

                if (posArgs.size() < 1 || posArgs.size() > 2) {
                    EventHandler.append("[CMD][ERR] Usage: kick <clientId> | kick <first_client> <last_client> [--ended-sim]");
                    break;
                }

                int firstId;
                int lastId;
                try {
                    firstId = Integer.parseInt(posArgs.get(0));
                    lastId = (posArgs.size() == 2) ? Integer.parseInt(posArgs.get(1)) : firstId;
                } catch (NumberFormatException e) {
                    EventHandler.append("[CMD][ERR] Invalid client ID range: " + String.join(" ", posArgs));
                    break;
                }

                if (firstId < 0 || lastId < 0 || firstId > lastId) {
                    EventHandler.append("[CMD][ERR] Invalid client ID range: [" + firstId + ".." + lastId + "]");
                    break;
                }

                SesionesCliente sesiones = server.getSesiones();
                int desconectados = 0;
                int filtradosPorFin = 0;
                java.util.Set<Integer> gruposAfectados = new java.util.LinkedHashSet<>();

                for (int id = firstId; id <= lastId; id++) {
                    if (sesiones.getSocketTCP(id) != null) {
                        if (endedSimulation && !sesiones.getFinSimulacion(id)) {
                            filtradosPorFin++;
                            continue;
                        }
                        gruposAfectados.add(sesiones.getGrupo(id));
                        server.desconectarCliente(id);
                        desconectados++;
                    }
                }

                for (int grupo : gruposAfectados) {
                    server.notificarActualizacionTamGrupo(grupo);
                }

                if (desconectados == 0) {
                    if (firstId == lastId) {
                        String reason = (endedSimulation && filtradosPorFin > 0) ? " (simulation not ended)" : "";
                        EventHandler.append("[CMD][ERR] Client ID not eligible for kick: " + firstId + reason);
                    } else {
                        String reason = (endedSimulation && filtradosPorFin > 0)
                                ? " (none with ended simulation; skipped " + filtradosPorFin + ")"
                                : "";
                        EventHandler.append("[CMD][ERR] No active clients in range [" + firstId + ".." + lastId + "]" + reason);
                    }
                } else if (firstId == lastId) {
                    EventHandler.append("[CMD] Kicked client ID: " + firstId);
                } else {
                    String skippedInfo = (endedSimulation && filtradosPorFin > 0) ? " (skipped " + filtradosPorFin + " running)" : "";
                    EventHandler.append("[CMD] Kicked " + desconectados + " client(s) in range [" + firstId + ".." + lastId + "]" + skippedInfo);
                }
                break;
            }
            case "fragment": {
                if (args.size() != 2) {
                    EventHandler.append("[CMD][ERR] Usage: fragment <percentage>");
                    break;
                }

                double porcentaje;
                try {
                    porcentaje = Double.parseDouble(args.get(1));
                } catch (NumberFormatException e) {
                    EventHandler.append("[CMD][ERR] Invalid percentage: " + args.get(1));
                    break;
                }

                if (!Double.isFinite(porcentaje) || porcentaje < 0.0 || porcentaje > 100.0) {
                    EventHandler.append("[CMD][ERR] Percentage must be between 0.0 and 100.0: " + args.get(1));
                    break;
                }

                if (server == null || server.getSesiones() == null) {
                    EventHandler.append("[CMD][ERR] Server sessions not available");
                    break;
                }

                SesionesCliente sesiones = server.getSesiones();
                int activosTotales = sesiones.getTotalOcupados();
                if (activosTotales == 0) {
                    EventHandler.append("[CMD][ERR] No active clients to fragment");
                    break;
                }

                int objetivo = (int) Math.round((porcentaje / 100.0) * activosTotales);
                if (porcentaje > 0.0 && objetivo == 0) {
                    objetivo = 1;
                }
                objetivo = Math.min(objetivo, activosTotales);

                java.util.List<Integer> idsActivos = new java.util.ArrayList<>(activosTotales);
                int limite = sesiones.getCapacidadActual();
                for (int id = 0; id < limite; id++) {
                    if (sesiones.getSocketTCP(id) != null) {
                        idsActivos.add(id);
                    }
                }

                java.util.Collections.shuffle(idsActivos, java.util.concurrent.ThreadLocalRandom.current());

                int desconectados = 0;
                java.util.Set<Integer> gruposAfectados = new java.util.LinkedHashSet<>();

                for (int i = 0; i < objetivo && i < idsActivos.size(); i++) {
                    int id = idsActivos.get(i);
                    if (sesiones.getSocketTCP(id) != null) {
                        gruposAfectados.add(sesiones.getGrupo(id));
                        server.desconectarCliente(id);
                        desconectados++;
                    }
                }

                for (int grupo : gruposAfectados) {
                    server.notificarActualizacionTamGrupo(grupo);
                }

                EventHandler.append(
                    String.format(
                        java.util.Locale.ROOT,
                        "[CMD] Fragmented %.2f%%: disconnected %d/%d client(s)",
                        porcentaje,
                        desconectados,
                        activosTotales
                    )
                );
                break;
            }
            case "start": {
                if (args.size() > 3) {
                    EventHandler.append("[CMD][ERR] Usage: start | start <clientId> | start <first_client> <last_client>");
                    break;
                }

                if (args.size() == 1) {
                    int enviados = server.iniciarSimulacion();
                    if (enviados <= 0) {
                        EventHandler.append("[CMD][ERR] No waiting clients available to start simulation");
                    } else {
                        EventHandler.append("[CMD] Simulation started for " + enviados + " waiting client(s) [ALL]");
                    }
                    break;
                }

                int firstId;
                int lastId;
                try {
                    firstId = Integer.parseInt(args.get(1));
                    lastId = (args.size() == 3) ? Integer.parseInt(args.get(2)) : firstId;
                } catch (NumberFormatException e) {
                    EventHandler.append("[CMD][ERR] Invalid client ID range: " + String.join(" ", args.subList(1, args.size())));
                    break;
                }

                if (firstId < 0 || lastId < 0 || firstId > lastId) {
                    EventHandler.append("[CMD][ERR] Invalid client ID range: [" + firstId + ".." + lastId + "]");
                    break;
                }

                int enviados = server.iniciarSimulacion(firstId, lastId);
                if (enviados <= 0) {
                    if (firstId == lastId) {
                        EventHandler.append("[CMD][ERR] Client ID not eligible to start simulation: " + firstId);
                    } else {
                        EventHandler.append("[CMD][ERR] No eligible waiting clients in range [" + firstId + ".." + lastId + "]");
                    }
                } else if (firstId == lastId) {
                    EventHandler.append("[CMD] Simulation started for client ID: " + firstId);
                } else {
                    EventHandler.append("[CMD] Simulation started for " + enviados + " client(s) in range [" + firstId + ".." + lastId + "]");
                }
                break;
            }
            case "clear":
                EventHandler.clear();
                break;
            case "exit":
                System.exit(0);
                break;
            default:
                EventHandler.append("[CMD][ERR] Unknown command: " + command);
        }

        repaintActiveViews();
    }
}