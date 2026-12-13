package ui;

import proyectoarc_servidor.Servidor;
import proyectoarc_servidor.SesionesCliente;
import ui.ServerUI.ModuleType;
import proyectoarc_servidor.EventHandler;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import java.util.ArrayList;
import java.util.Arrays;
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
        SERVER_INFO,
        EVENT_STREAM,
        LATENCY_GRAPH,
        LATENCY_GRAPH_IP,
        GROUP_GRID,
        VIEW_LINE,
        VIEW_POLAR,
        VIEW_CLUSTER,
        VIEW_PLANE,
        VIEW_SPHERE
    }

    public enum ViewType {
        DEFAULT(
            ModuleType.VIEW_LINE,
            ModuleType.EVENT_STREAM,
            ModuleType.SERVER_INFO,
            ModuleType.LATENCY_GRAPH,
            ModuleType.GROUP_GRID
        ),
        MULTICLIENT(
            ModuleType.VIEW_LINE,
            ModuleType.EVENT_STREAM,
            ModuleType.SERVER_INFO,
            ModuleType.LATENCY_GRAPH,
            ModuleType.LATENCY_GRAPH_IP
        ),
        SPATIAL(
            ModuleType.VIEW_SPHERE,
            ModuleType.EVENT_STREAM,
            ModuleType.VIEW_CLUSTER,
            ModuleType.VIEW_POLAR,
            ModuleType.VIEW_PLANE
        ),
        VISUAL(
            ModuleType.VIEW_PLANE,
            ModuleType.VIEW_CLUSTER,
            ModuleType.VIEW_SPHERE,
            ModuleType.VIEW_POLAR,
            ModuleType.VIEW_LINE
        ),
        NETWORK(
            ModuleType.VIEW_CLUSTER,
            ModuleType.EVENT_STREAM,
            ModuleType.SERVER_INFO,
            ModuleType.GROUP_GRID,
            ModuleType.LATENCY_GRAPH
        ),
        ANALYTICS(
            ModuleType.LATENCY_GRAPH,
            ModuleType.EVENT_STREAM,
            ModuleType.LATENCY_GRAPH_IP,
            ModuleType.SERVER_INFO,
            ModuleType.GROUP_GRID
        );

        public final ModuleType main;
        public final ModuleType bot;
        public final ModuleType side1;
        public final ModuleType side2;
        public final ModuleType side3;
        ViewType(ModuleType main,ModuleType bot,ModuleType side1,ModuleType side2,ModuleType side3) {
            this.main = main;
            this.bot = bot;
            this.side1 = side1;
            this.side2 = side2;
            this.side3 = side3;
        }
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
    private ViewType currentView = ViewType.DEFAULT;

    private final List<String> commandHistory = new ArrayList<>();
    private int historyIndex = -1;
    private String commandDraft = "";
    public ServerUI(Servidor server) {
        this.server = server;
        super("SERVER CONTROL");
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 800);
        setLocationRelativeTo(null);

        rootPanel.setBackground(Palette.BG_COLOR);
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
                configureActiveView(slot, LatencyGraphIp.class, LatencyGraphIp::recordSample);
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

    private void repaintCommandField() {
        commandField.setBackground(Palette.BG_SECONDARY_COLOR);
        commandField.setForeground(Palette.PRIMARY_COLOR);
        commandField.setCaretColor(Palette.PRIMARY_COLOR);
        commandField.setFont(Palette.FONT_BODY);
        commandField.setBorder(BorderFactory.createLineBorder(Palette.PRIMARY_COLOR, 1));
    }

    private void configureCommandField() {
        repaintCommandField();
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
                        ? raw.substring(CMD_PREFIX.length()).trim()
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

    private void applyView(ViewType view) {

        setSlotView(SlotType.MAIN, moduleFor(view.main));
        setSlotView(SlotType.BOT, moduleFor(view.bot));
        setSlotView(SlotType.SIDE1, moduleFor(view.side1));
        setSlotView(SlotType.SIDE2, moduleFor(view.side2));
        setSlotView(SlotType.SIDE3, moduleFor(view.side3));

        currentView = view;
    }

    public void setSlotView(SlotType slot, ModulePanel panel) {
        slotFor(slot).setView(panel);
    }

    public ModulePanel getSlotView(SlotType slot) {
        return slotFor(slot).getView();
    }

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
            case LATENCY_GRAPH_IP -> new LatencyGraphIp(server, SAMPLE_INTERVAL_MS, SAMPLE_AMOUNT);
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

    private void appendWrappedList(String prefix, String[] items, int maxChars) {
        StringBuilder line = new StringBuilder(prefix);

        for (String item : items) {
            String separator = line.length() > prefix.length() ? "  |  " : "";

            if (line.length() + separator.length() + item.length() > maxChars
                    && line.length() > prefix.length()) {
                EventHandler.append(line.toString());
                line = new StringBuilder(" ");
                separator = "";
            }

            line.append(separator).append(item);
        }

        if (line.length() > 0) {
            EventHandler.append(line.toString());
        }
    }

    private void processedCommand(String command) {
        ArrayList<String> args = new ArrayList<>();

        args.addAll(List.of(command.trim().toLowerCase().split("\\s+")));

        switch (args.get(0)) {
            case "show": {
                if (args.size() != 3) {
                    EventHandler.append("[CMD][ERR] Usage: show <module> <slot>");
                    break;
                }

                String moduleName = args.get(1).toUpperCase().replace('.', '_');
                String slotName = args.get(2).toUpperCase();

                try {
                    SlotType slot = SlotType.valueOf(slotName);
                    ModuleType module = ModuleType.valueOf(moduleName);

                    setSlotView(slot, moduleFor(module));
                    EventHandler.append("[CMD] Displaying " + moduleName + " in " + slotName);
                } catch (IllegalArgumentException e) {
                    EventHandler.append("[CMD][ERR] Invalid module or slot: " + moduleName + ", " + slotName);
                    EventHandler.append("Available slots: " +Arrays.stream(SlotType.values()).map(Enum::name)
                            .collect(Collectors.joining("  |  ")));

                    appendWrappedList("Available modules:  ", Arrays.stream(ModuleType.values()).map(Enum::name)
                    .toArray(String[]::new),70);
                }
                break;
            }
            case "view": {
                if (args.size() != 2) {
                    EventHandler.append("[CMD][ERR] Usage: view <view>");
                    break;
                }

                String viewName = args.get(1).toUpperCase();

                try {
                    ViewType view = ViewType.valueOf(viewName);

                    applyView(view);

                    EventHandler.append("[CMD] Switched to " + viewName + " view");

                } catch (IllegalArgumentException e) {
                    EventHandler.append("[CMD][ERR] Invalid view: " + viewName);

                    EventHandler.append("Available views: "
                        + Arrays.stream(ViewType.values())
                            .map(Enum::name)
                            .collect(Collectors.joining("  |  ")));
                }

                break;
            }
            case "swap":
                if (args.size() < 3) {
                    EventHandler.append("[CMD][ERR] Usage: swap <slot> <slot>");
                    break;
                }
                String slot1Name = args.get(1).toUpperCase();
                String slot2Name = args.get(2).toUpperCase();
                try {
                    SlotType slot1 = SlotType.valueOf(slot1Name);
                    SlotType slot2 = SlotType.valueOf(slot2Name);
                    if (slot1Name.equals(slot2Name)) {
                        EventHandler.append("[CMD][ERR] Cannot swap the same slot: " + slot1Name);
                        break;
                    }
                    ModulePanel module1 = getSlotView(slot1);
                    ModulePanel module2 = getSlotView(slot2);
                    setSlotView(slot1, module2);
                    setSlotView(slot2, module1);
                    EventHandler.append("[CMD] Swapped slots: " + slot1Name + " <-> " + slot2Name);
                } catch (IllegalArgumentException e) {
                    EventHandler.append("[CMD][ERR] Invalid slots names: " + slot1Name + ", " + slot2Name);
                    EventHandler.append("Available slots: " +Arrays.stream(SlotType.values()).map(Enum::name)
                            .collect(Collectors.joining("  |  ")));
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
                    EventHandler.append("Available slots: " +Arrays.stream(SlotType.values()).map(Enum::name)
                            .collect(Collectors.joining("  |  ")));
                }
                break;
            case "filter": {
                if (args.size() != 3) {
                    EventHandler.append("[CMD][ERR] Usage: filter <event> <on/off>");
                    break;
                }

                String event = args.get(1).toUpperCase().replace('.', '_');
                String state = args.get(2).toLowerCase();

                if (!state.equals("on") && !state.equals("off")) {
                    EventHandler.append("[CMD][ERR] State must be ON or OFF");
                    break;
                }

                try {
                    if (state.equals("on")) EventHandler.enable(event);
                    else EventHandler.disable(event);

                    EventHandler.append("[CMD] Filter " + event + " -> " + state.toUpperCase());
                } catch (Exception e) {
                    EventHandler.append("[CMD][ERR] Unknown event filter: " + event);
                    String filtros = Arrays.stream(EventHandler.Tag.values())
                        .map(tag -> tag.name().replace('_', '.'))
                        .collect(Collectors.joining("  |  "));

                    EventHandler.append("Available filters: " + filtros);
                }
                break;
            }
            case "kick": {
                boolean endedSim = args.contains("--ended-sim") || args.contains("-e");
                List<String> posArgs = new ArrayList<>();

                for (int i = 1; i < args.size(); i++) {
                    String arg = args.get(i);
                    if (!arg.equals("--ended-sim") && !arg.equals("-e")) posArgs.add(arg);
                }

                if (posArgs.size() > 2) {
                    EventHandler.append("[CMD][ERR] Usage: kick [clientId [lastId] | IP] [--ended-sim]");
                    break;
                }

                SesionesCliente sesiones = server.getSesiones();
                int capacidad = sesiones.getCapacidadActual();

                Integer firstId = null, lastId = null;
                String targetIP = null;

                if (posArgs.size() == 1) {
                    String arg = posArgs.get(0);

                    if (arg.contains(".") || arg.contains(":")) {
                        targetIP = arg;
                    } else {
                        try {
                            firstId = lastId = Integer.parseInt(arg);
                        } catch (NumberFormatException e) {
                            EventHandler.append("[CMD][ERR] Invalid client ID or IP: " + arg);
                            break;
                        }
                    }
                } else if (posArgs.size() == 2) {
                    try {
                        firstId = Integer.parseInt(posArgs.get(0));
                        lastId = Integer.parseInt(posArgs.get(1));
                    } catch (NumberFormatException e) {
                        EventHandler.append("[CMD][ERR] Invalid client ID range");
                        break;
                    }
                }

                if (firstId != null && (firstId < 0 || lastId < firstId || lastId >= capacidad)) {
                    EventHandler.append("[CMD][ERR] Invalid client ID range: [" + firstId + ".." + lastId + "]");
                    break;
                }

                int desconectados = 0;
                int filtrados = 0;
                java.util.Set<Integer> gruposAfectados = new java.util.LinkedHashSet<>();

                int inicio = firstId == null ? 0 : firstId;
                int fin = lastId == null ? capacidad - 1 : lastId;

                for (int id = inicio; id <= fin; id++) {
                    java.net.Socket socket = sesiones.getSocketTCP(id);

                    if (socket == null || socket.isClosed()) continue;

                    if (targetIP != null &&
                            !socket.getInetAddress().getHostAddress().equalsIgnoreCase(targetIP)) continue;

                    if (endedSim && sesiones.getSimulacionIniciada(id)) {
                        filtrados++;
                        continue;
                    }

                    gruposAfectados.add(sesiones.getGrupo(id));
                    server.desconectarCliente(id);
                    desconectados++;
                }

                for (int grupo : gruposAfectados)
                    server.notificarActualizacionTamGrupo(grupo);

                if (desconectados == 0) {
                    EventHandler.append("[CMD][ERR] No eligible clients found"
                            + (targetIP != null ? " for IP " + targetIP : "")
                            + (endedSim ? " [ENDED-SIM]" : ""));
                } else {
                    String target = targetIP != null ? "IP " + targetIP
                            : firstId == null ? "ALL"
                            : firstId.equals(lastId) ? "ID " + firstId
                            : "RANGE " + firstId + "-" + lastId;

                    EventHandler.append("[CMD] Kicked " + desconectados + " client(s) [" + target + "]"
                            + (endedSim ? " [ENDED-SIM]" : "")
                            + (filtrados > 0 ? " | Skipped: " + filtrados : ""));
                }

                break;
            }
            case "fragment": {
                boolean uniform = args.contains("--uniform");
                List<String> posArgs = new ArrayList<>();

                for (int i = 1; i < args.size(); i++) {
                    String arg = args.get(i);
                    if (!arg.equals("--uniform")) {
                        posArgs.add(arg);
                    }
                }

                if (posArgs.size() != 1) {
                    EventHandler.append("[CMD][ERR] Usage: fragment <percentage> [--uniform]");
                    break;
                }

                double porcentaje;
                try {
                    porcentaje = Double.parseDouble(posArgs.get(0));
                } catch (NumberFormatException e) {
                    EventHandler.append("[CMD][ERR] Invalid percentage: " + posArgs.get(0));
                    break;
                }

                if (!Double.isFinite(porcentaje) || porcentaje < 0.0 || porcentaje > 100.0) {
                    EventHandler.append("[CMD][ERR] Percentage must be between 0.0 and 100.0: " + posArgs.get(0));
                    break;
                }

                if (server == null || server.getSesiones() == null) {
                    EventHandler.append("[CMD][ERR] Server sessions not available");
                    break;
                }

                SesionesCliente sesiones = server.getSesiones();
                int activosTotales = sesiones.getTotalOcupados();

                if (activosTotales == 0) {
                    EventHandler.append("[CMD][ERR] No active clients to disconnect");
                    break;
                }

                java.util.Map<Integer, java.util.List<Integer>> clientesPorGrupo = new java.util.LinkedHashMap<>();

                int limite = sesiones.getCapacidadActual();

                for (int id = 0; id < limite; id++) {
                    java.net.Socket socket = sesiones.getSocketTCP(id);

                    if (socket == null || socket.isClosed()) continue;

                    int grupo = sesiones.getGrupo(id);

                    clientesPorGrupo
                        .computeIfAbsent(grupo, k -> new java.util.ArrayList<>())
                        .add(id);
                }

                java.util.List<Integer> seleccionados = new java.util.ArrayList<>();

                if (uniform) {
                    for (java.util.List<Integer> idsGrupo : clientesPorGrupo.values()) {
                        int objetivoGrupo = (int) Math.round((porcentaje / 100.0) * idsGrupo.size());

                        if (porcentaje > 0.0 && objetivoGrupo == 0) {
                            objetivoGrupo = 1;
                        }

                        objetivoGrupo = Math.min(objetivoGrupo, idsGrupo.size());

                        java.util.Collections.shuffle(
                            idsGrupo,
                            java.util.concurrent.ThreadLocalRandom.current()
                        );

                        seleccionados.addAll(idsGrupo.subList(0, objetivoGrupo));
                    }
                } else {
                    java.util.List<Integer> idsActivos = new java.util.ArrayList<>(activosTotales);

                    for (java.util.List<Integer> idsGrupo : clientesPorGrupo.values()) {
                        idsActivos.addAll(idsGrupo);
                    }

                    int objetivo = (int) Math.round((porcentaje / 100.0) * idsActivos.size());

                    if (porcentaje > 0.0 && objetivo == 0) {
                        objetivo = 1;
                    }

                    objetivo = Math.min(objetivo, idsActivos.size());

                    java.util.Collections.shuffle(
                        idsActivos,
                        java.util.concurrent.ThreadLocalRandom.current()
                    );

                    seleccionados.addAll(idsActivos.subList(0, objetivo));
                }

                int desconectados = 0;
                java.util.Set<Integer> gruposAfectados = new java.util.LinkedHashSet<>();

                for (int id : seleccionados) {
                    if (sesiones.getSocketTCP(id) == null) continue;

                    gruposAfectados.add(sesiones.getGrupo(id));
                    server.desconectarCliente(id);
                    desconectados++;
                }

                for (int grupo : gruposAfectados) {
                    server.notificarActualizacionTamGrupo(grupo);
                }

                EventHandler.append(
                    String.format(
                        java.util.Locale.ROOT,
                        "[CMD] Fragmented %.2f%%: disconnected %d/%d client(s)%s",
                        porcentaje,
                        desconectados,
                        activosTotales,
                        uniform ? " [UNIFORM]" : ""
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
                    int totalIniciados = server.totalSimulacionesIniciadas();
                    if (enviados <= 0) {
                        EventHandler.append("[CMD][ERR] No waiting clients available to start simulation. Total started: " + totalIniciados);
                    } else {
                        EventHandler.append("[CMD] Simulation started for " + enviados + " waiting client(s). Total started: " + totalIniciados);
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
                int totalIniciados = server.totalSimulacionesIniciadas();
                if (enviados <= 0) {
                    if (firstId == lastId) {
                        EventHandler.append("[CMD][ERR] Client ID not eligible to start simulation: " + firstId + " (total started: " + totalIniciados + ")");
                    } else {
                        EventHandler.append("[CMD][ERR] No eligible waiting clients in range [" + firstId + ".." + lastId + "] (total started: " + totalIniciados + ")");
                    }
                } else if (firstId == lastId) {
                    EventHandler.append("[CMD] Simulation started for client ID: " + firstId + " (started now: " + enviados + ", total started: " + totalIniciados + ")");
                } else {
                    EventHandler.append("[CMD] Simulation started for " + enviados + " client(s) in range [" + firstId + ".." + lastId + "] (total started: " + totalIniciados + ")");
                }
                break;
            }
            case "help": {
                EventHandler.append("========================================");
                EventHandler.append("             COMMAND HELP");
                EventHandler.append("========================================");

                EventHandler.append("[VIEW] DISPLAY CONTROL");
                EventHandler.append(" show <module> <slot>      Display module in slot");
                EventHandler.append(" view <view>               Change complete panel layout");
                EventHandler.append(" swap <slot> <slot>        Exchange two slots");
                EventHandler.append(" copy <slot> <slot>        Clone module state");

                EventHandler.append("----------------------------------------");
                EventHandler.append("[EVENT] EVENT CONTROL");
                EventHandler.append(" filter <event> <on/off>   Enable/disable event filter");
                EventHandler.append(" clear                     Clear event stream");

                EventHandler.append("----------------------------------------");
                EventHandler.append("[CLIENT] SESSION CONTROL");
                EventHandler.append(" kick                      Disconnect all clients");
                EventHandler.append(" kick <id>                 Disconnect client");
                EventHandler.append(" kick <first> <last>       Disconnect client range");
                EventHandler.append(" kick <ip>                 Disconnect clients by IP");
                EventHandler.append(" kick --ended-sim          Disconnect completed simulations");
                EventHandler.append(" kick <target> --ended-sim Apply completion filter");
                EventHandler.append(" start                     Start all waiting clients");
                EventHandler.append(" start <id>                Start client simulation");
                EventHandler.append(" start <first> <last>      Start client range");
                EventHandler.append(" fragment <perc>           Randomly disconnect clients");
                EventHandler.append(" fragment <perc> --uniform Randomly disconnect clients uniformly per group");

                EventHandler.append("----------------------------------------");
                EventHandler.append("[SYSTEM] SYSTEM CONTROL");
                EventHandler.append(" help                      Display this reference");
                EventHandler.append(" exit                      Shutdown application");
                EventHandler.append(" theme <theme>             Change theme");

                EventHandler.append("----------------------------------------");

                EventHandler.append("[SLOTS]");
                EventHandler.append(" " + Arrays.stream(SlotType.values())
                        .map(Enum::name)
                        .collect(Collectors.joining("  |  ")));


                EventHandler.append("[MODULES]");
                appendWrappedList(" ", Arrays.stream(ModuleType.values())
                    .map(Enum::name)
                    .toArray(String[]::new), 70);

                EventHandler.append("[VIEWS]");
                appendWrappedList(" ", Arrays.stream(ViewType.values())
                    .map(Enum::name)
                    .toArray(String[]::new), 70);
                    
                EventHandler.append("[FILTERS]");

                String filtros = Arrays.stream(EventHandler.Tag.values())
                        .map(tag -> tag.name().replace('_', '.'))
                        .collect(Collectors.joining("  |  "));

                EventHandler.append(" " + filtros);

                EventHandler.append("[THEMES]");
                appendWrappedList( " ", Palette.getThemeNames().toArray(new String[0]), 70);
                break;
            }
            case "theme":
                if (args.size() < 2) {
                    EventHandler.append("[CMD][ERR] Usage: theme <name>");
                    break;
                }

                String themeName = args.get(1).toUpperCase();

                if (Palette.setTheme(themeName)) {
                    EventHandler.append("[CMD] Theme changed: " + Palette.getThemeName());
                    rootPanel.repaint();
                } else {
                    EventHandler.append("[CMD][ERR] Invalid theme name: " + themeName);
                    appendWrappedList( "[CMD] Available themes: ", Palette.getThemeNames().toArray(new String[0]),70 );
                }
                break;
            case "clear":
                EventHandler.clear();
                break;
            case "exit":
                refreshTimer.stop();
                sampleTimer.stop();
                // Aquí detener servidor y cerrar sesiones.
                dispose();
                System.exit(0);
                break;
            default:
                EventHandler.append("[CMD][ERR] Unknown command: " + command);
        }

        repaintActiveViews();
        repaintCommandField();
    }
}