package proyectoarc_servidor;

import paquetes.*;

import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Servidor {
    private int tam_max_grupo;
    private volatile boolean activo;

    private final SesionesCliente sesiones;

    private final int puertoTCP;
    private final int puertoUDP;
    private static final int NUM_HILOS_UDP = 8;
    private DatagramSocket[] socketsUDP;

    private ServerSocket serverSocket;

    // Buffers persistentes para operaciones del servidor
    private final byte[] arrayEntradaRegistros = new byte[1024];
    private final ByteBuffer bufferEntradaRegistros = ByteBuffer.wrap(arrayEntradaRegistros);

    //Variables auxiliares para las gráficas de la latencia media total
    private double sumaLatenciaMediaTotal = 0.0;
    private int cuentaLatenciaMediaTotal = 0;
    private double LatenciaMediaTotal = 0.0;

    //Variables para las gráficas del thhroughput
    private long throughput = 0;
    private long throughput_ = 0;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private long paquetesRecibidosThroughput = 0L;
    private long tiempoInicioThroughput = 0L;
    private long tiempoFinThroughput = 0L;
    private long tiempoSimulacionThroughput = 0L;

    public Servidor(int _v) {
        puertoTCP = 5000;
        puertoUDP = 7001;

        try {
            this.socketsUDP = new DatagramSocket[NUM_HILOS_UDP];
            for (int i = 0; i < NUM_HILOS_UDP; i++) {
                this.socketsUDP[i] = new DatagramSocket(this.puertoUDP + i);
                this.socketsUDP[i].setReceiveBufferSize(8 * 1024 * 1024);
                this.socketsUDP[i].setSendBufferSize(8 * 1024 * 1024);
            }
        } catch (Exception e) {}

        activo = true;
        tam_max_grupo = _v;
        this.sesiones = new SesionesCliente(tam_max_grupo);

        // Filtros
        EventHandler.disable("UDP_IT");
        EventHandler.disable("UDP_ACK");
        EventHandler.disable("TCP_LAT");
        EventHandler.enable("TCP_DSC");
    }

    public void run() throws IOException {
        try {
            conectarTCP();

            for (int i = 0; i < NUM_HILOS_UDP; i++) {
                final int idx = i;

                Thread hiloUDP = new Thread(
                    () -> bucleEscuchaUDP(socketsUDP[idx]),
                    "Hilo-UDP-" + idx
                );

                hiloUDP.setPriority(Thread.NORM_PRIORITY - 3);
                hiloUDP.start();
            }

            timer.scheduleAtFixedRate(() -> resetThroughput(),1,1,TimeUnit.SECONDS);

            Thread hiloRegistros = new Thread(
                this::bucleEscuchaRegistros,
                "Hilo-Registros-Servidor"
            );

            hiloRegistros.setPriority(Thread.NORM_PRIORITY - 1);
            hiloRegistros.start();

            Thread hiloTCP = new Thread(
                this::bucleEscuchaTCP,
                "Hilo-TCP-Servidor"
            );

            hiloTCP.setPriority(Thread.NORM_PRIORITY - 2);
            hiloTCP.start();

        } catch (IOException e) {
            if (activo) {
                System.err.println("Error de red en servidor: " + e.getMessage());
            }
        }
    }

    public void bucleEscuchaUDP(DatagramSocket socket) {
        byte[] bufferRecepcion = new byte[64];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);

        ByteBuffer bufferSalidaLocal = ByteBuffer.allocate(64);
        DatagramPacket datagramaSalida = new DatagramPacket(bufferSalidaLocal.array(), 0);

        PaqueteIteracion iter = new PaqueteIteracion();
        PaqueteRespuestaIteracion ack = new PaqueteRespuestaIteracion();

        try {
            while (activo) {
                paqueteEntrante.setLength(bufferRecepcion.length);
                socket.receive(paqueteEntrante);
                int longitud = paqueteEntrante.getLength();

                if (longitud < 1) {
                    continue;
                }

                bufferDecodificador.position(0);
                bufferDecodificador.limit(paqueteEntrante.getLength());
                TipoPaquete tipo = TipoPaquete.desdeId(bufferDecodificador.get());

                switch (tipo) {
                    case ITERACION -> {
                        registrarPaqueteUDPThroughput();
                        iter.LeerDe(bufferDecodificador);

                        int grupo = iter.id_origen / tam_max_grupo;
                        int inicio = grupo * tam_max_grupo;
                        int fin = Math.min(inicio + tam_max_grupo, sesiones.getCapacidadActual());

                        if (EventHandler.accepts("UDP_IT")) {
                            EventHandler.append("[UDP][IT] Received iteration from client " + iter.id_origen + ", redirecting to group members");
                        }

                        Socket[] sockets = sesiones.getSocketsTCP();
                        for (int i = inicio; i < fin; i++) {
                            if (i != iter.id_origen && sockets[i] != null) {
                                sesiones.enviarPaqueteUDP(i, iter, bufferSalidaLocal, datagramaSalida, socket);
                            }
                        }

                        sesiones.setCoords(iter.id_origen, iter.coords[0], iter.coords[1]);
                    }
                    case RESPUESTA_ITERACION -> {
                        registrarPaqueteUDPThroughput();
                        ack.LeerDe(bufferDecodificador);
                        if (EventHandler.accepts("UDP_ACK")) {
                            EventHandler.append("[UDP][ACK] Sending iteration acknowledgment to client " + ack.id_destino);
                        }
                        sesiones.enviarPaqueteUDP(ack.id_destino, ack, bufferSalidaLocal, datagramaSalida, socket);
                    }
                    default -> {}
                }
            }
        } catch (IOException e) {
            if (activo) System.err.println("Error UDP: " + e.getMessage());
        }
    }

    public void conectarTCP() throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(puertoTCP), 1000);
        EventHandler.append("[TCP] TCP Server connected on port " + puertoTCP);
    }
    
    public void bucleEscuchaRegistros() {
        while (activo) {
            try {
                Socket nuevoSocket = serverSocket.accept();
                nuevoSocket.setTcpNoDelay(true);
                
                ByteBuffer bufferLocal = ByteBuffer.allocate(1024);

                try {
                    InputStream in = nuevoSocket.getInputStream();
                    int totalLeidos = 0;

                    while (totalLeidos < PaqueteSolicitudAcceso.TAM_PAQUETE) {
                        int leidos = in.read(
                            arrayEntradaRegistros,
                            totalLeidos,
                            PaqueteSolicitudAcceso.TAM_PAQUETE - totalLeidos
                        );
                        if (leidos == -1) {
                            break;
                        }
                        totalLeidos += leidos;
                    }

                    if (totalLeidos < PaqueteSolicitudAcceso.TAM_PAQUETE) {
                        nuevoSocket.close();
                        continue;
                    }

                    bufferEntradaRegistros.clear();
                    bufferEntradaRegistros.limit(totalLeidos);

                    byte idTipo = bufferEntradaRegistros.get();
                    TipoPaquete tipo;
                    try {
                        tipo = TipoPaquete.desdeId(idTipo);
                    } catch (IllegalArgumentException e) {
                        nuevoSocket.close();
                        continue;
                    }

                    if (tipo == TipoPaquete.SOLICITUD_ACCESO) {
                        PaqueteSolicitudAcceso solicitud = new PaqueteSolicitudAcceso();
                        solicitud.LeerDe(bufferEntradaRegistros);

                        int idAsignada = sesiones.siguienteIdLibreDesde(solicitud.id_grupo * tam_max_grupo);
                        sesiones.registrar(
                            idAsignada,
                            nuevoSocket,
                            solicitud.puerto_udp_cliente,
                            0.0f,
                            0.0f,
                            0.0f
                        );

                        if (EventHandler.accepts("TCP_REG")) {
                            EventHandler.append("[TCP][REG] Registered client ID " + idAsignada);
                        }
                        int grupoAsignado = idAsignada / tam_max_grupo;
                        int puertoUdpAsignado = puertoUDP + (grupoAsignado % NUM_HILOS_UDP);
                        
                        PaqueteRespuestaAcceso respuesta = new PaqueteRespuestaAcceso(
                            idAsignada,
                            grupoAsignado,
                            tam_max_grupo,
                            puertoUdpAsignado,
                            solicitud.iniciar_al_conectar
                        );
                        sesiones.enviarPaqueteTCP(idAsignada, respuesta, bufferLocal);
                        if(solicitud.iniciar_al_conectar)
                            iniciarSimulacion(idAsignada, idAsignada);

                        notificarActualizacionTamGrupo(sesiones.getGrupo(idAsignada));
                    } else {
                        nuevoSocket.close();
                    }
                } catch (IOException e) {
                    try {
                        nuevoSocket.close();
                    } catch (IOException ignored) {
                    }
                    System.err.println("Error en conexion de registro: " + e.getMessage());
                }
            } catch (IOException e) {
                if (activo) {
                    System.err.println("Error aceptando nuevo cliente: " + e.getMessage());
                }
            }
        }
    }

    public void bucleEscuchaTCP() {
        while (activo) {
            try {
                Socket[] sockets = sesiones.getSocketsTCP();
                int maxId = sesiones.getMaxIdRegistrado();

                for (int id = 0; id <= maxId; id++) {
                    Socket socket = sockets[id];
                    if (socket == null || socket.isClosed()) continue;

                    InputStream entrada = sesiones.getStreamEntrada(id);
                    ByteBuffer buf = sesiones.getBufferTCP(id);
                    if (buf == null || entrada.available() <= 0) continue;

                    if (!buf.hasRemaining()) buf.compact();

                    int leidos = entrada.read(buf.array(), buf.position(), buf.remaining());
                    if (leidos == -1) {
                        desconectarCliente(id);
                        continue;
                    }

                    buf.position(buf.position() + leidos);
                    buf.flip();

                    lecturaPaquetes:
                    while (buf.hasRemaining()) {
                        int inicio = buf.position();
                        TipoPaquete tipo;

                        try {
                            tipo = TipoPaquete.desdeId(buf.get());
                        } catch (IllegalArgumentException e) {
                            System.err.println("Paquete desconocido desde cliente " + id);
                            desconectarCliente(id);
                            buf.position(buf.limit());
                            break;
                        }

                        switch (tipo) {
                            case LATENCIA -> {
                                if (buf.remaining() < PaqueteLatencia.TAM_PAQUETE - Byte.BYTES) {
                                    buf.position(inicio);
                                    break lecturaPaquetes;
                                }

                                PaqueteLatencia lat = new PaqueteLatencia();
                                lat.LeerDe(buf);

                                if (EventHandler.accepts("TCP_LAT"))
                                    EventHandler.append("[TCP][LAT] Latency from client " + lat.id_origen
                                            + ": " + lat.latencia);

                                sesiones.setLatencia(lat.id_origen, lat.latencia);
                                //Cálculo para la latencia para las gráficas finales de latencia media total
                                synchronized (this) {
                                        sumaLatenciaMediaTotal += lat.latencia;
                                        cuentaLatenciaMediaTotal++;
                                        LatenciaMediaTotal = (cuentaLatenciaMediaTotal > 0)
                                                ? (sumaLatenciaMediaTotal / cuentaLatenciaMediaTotal)
                                                : 0.0;
                                }

                                if (lat.finSimulacion) {
                                    sesiones.setSimulacionIniciada(lat.id_origen, false);
                                    notificarSiTodosTerminaron();
                                }
                            }

                            case CIERRE_SESION -> {
                                PaqueteCierreSesion cierre = new PaqueteCierreSesion();
                                cierre.LeerDe(buf);
                                if (EventHandler.accepts("TCP_DSC"))
                                    EventHandler.append("[TCP][DSC] Client " + cierre.id_cierre + ": No iterations left");
                                sesiones.setSimulacionIniciada(cierre.id_cierre, false);
                                buf.position(buf.limit());
                            }

                            default -> {
                                desconectarCliente(id);
                                buf.position(buf.limit());
                            }
                        }
                    }

                    buf.compact();
                }

                Thread.sleep(5);

            } catch (Exception e) {
                System.err.println("Error en bucleEscuchaTCP:");
                e.printStackTrace();
            }
        }
    }
    
    public void desconectarCliente(int id) {
        Socket socket = sesiones.getSocketTCP(id);
        if (socket == null) {
            return;
        }

        int grupo = sesiones.getGrupo(id);
        ByteBuffer bufferLocal = ByteBuffer.allocate(64);

        try {
            sesiones.enviarPaqueteTCP(id, new PaqueteCierreSesion(), bufferLocal);
        } catch (IOException e) {
            System.err.println("No se pudo enviar cierre al cliente: " + id);
        } finally {
            sesiones.liberar(id);
            if (EventHandler.accepts("TCP_DSC"))
                EventHandler.append("[TCP][DSC] Client " + id + ": disconnected");
            try {
                socket.close();
            } catch (IOException ignored) {}
        }

        notificarActualizacionTamGrupo(grupo);
    }

    public synchronized void notificarActualizacionTamGrupo(int grupo) {
        if (grupo < 0) {
            return;
        }

        int tamActualGrupo = sesiones.getTamGrupo(grupo);
        PaqueteActualizacionTamGrupo actualizacion = new PaqueteActualizacionTamGrupo(tamActualGrupo);

        ByteBuffer bufferLocal = ByteBuffer.allocate(1024);
        int inicio = grupo * tam_max_grupo;
        int fin = Math.min(inicio + tam_max_grupo, sesiones.getCapacidadActual());
        Socket[] sockets = sesiones.getSocketsTCP();

        for (int i = inicio; i < fin; i++) {
            if (sockets[i] != null) {
                try {
                    sesiones.enviarPaqueteTCP(i, actualizacion, bufferLocal);
                } catch (IOException e) {
                    System.err.println("No se pudo enviar actualizacion de grupo al cliente: " + i);
                }
            }
        }

    }

    public void setV(int _v) {
        tam_max_grupo = _v;
    }

    public float getLatenciaMedia() {
        return sesiones.getLatenciaMedia();
    }

    public int getCantidadClientes() {
        return sesiones.getTotalOcupados();
    }

    public int getTamMaxGrupo() {
        return tam_max_grupo;
    }

    public ArrayList<Integer> getOcupacion() {
        int grupos = sesiones.getNumGruposActivos();
        ArrayList<Integer> ocupacionGrupos = new ArrayList<>(grupos);
        for (int g = 0; g < grupos; g++) {
            ocupacionGrupos.add(sesiones.getTamGrupo(g));
        }
        return ocupacionGrupos;
    }

    public SesionesCliente getSesiones() {
        return sesiones;
    }

    public synchronized int iniciarSimulacion() {
        int maxId = sesiones.getMaxIdRegistrado();
        if (maxId < 0) {
            return 0;
        }
        return iniciarSimulacion(0, maxId);
    }

    public synchronized int iniciarSimulacion(int firstId, int lastId) {
        //Inicializamos el tiempo de inicio del throughput si aún no se ha hecho
        synchronized (this) {
            if (tiempoInicioThroughput == 0L) {
                paquetesRecibidosThroughput = 0L;
                tiempoInicioThroughput = System.currentTimeMillis();
            }
        }

        if (firstId < 0 || lastId < 0 || firstId > lastId) {
            return 0;
        }

        int maxId = sesiones.getMaxIdRegistrado();
        if (maxId < 0 || firstId > maxId) {
            return 0;
        }

        ByteBuffer bufferLocal = ByteBuffer.allocate(64);
        int limiteSuperior = Math.min(lastId, maxId);
        Socket[] sockets = sesiones.getSocketsTCP();
        int enviados = 0;

        for (int i = firstId; i <= limiteSuperior; i++) {
            if (sockets[i] != null && !sesiones.getSimulacionIniciada(i)) {
                try {
                    sesiones.enviarPaqueteTCP(
                        i,
                        new PaqueteInicioSimulacion(sesiones.getTamGrupo(sesiones.getGrupo(i))),
                        bufferLocal
                    );
                    sesiones.setSimulacionIniciada(i, true);
                    enviados++;
                } catch (IOException e) {
                    System.err.println("Error al enviar inicio de simulacion al cliente " + i + ": " + e.getMessage());
                }
            }
        }
        return enviados;
    }

    public synchronized void cerrarServidor() {
        if (!activo) return;

        activo = false;

        // Cerrar el socket TCP de escucha para desbloquear accept()
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("Error cerrando socket TCP: " + e.getMessage());
        }

        // Desconectar todos los clientes registrados
        int maxId = sesiones.getMaxIdRegistrado();

        for (int id = 0; id <= maxId; id++) {
            Socket socket = sesiones.getSocketTCP(id);

            if (socket != null && !socket.isClosed()) {
                desconectarCliente(id);
            }
        }

        // Cerrar socketsUDP
        if (socketsUDP != null) {
            for (DatagramSocket socket : socketsUDP) {
                if (socket != null && !socket.isClosed()) {
                    socket.close();
                }
            }
        }

        EventHandler.append("[SERVER] Server shutdown completed");
    }

    public int totalSimulacionesIniciadas() {
        int maxId = sesiones.getMaxIdRegistrado();
        if (maxId < 0) {
            return 0;
        }

        Socket[] sockets = sesiones.getSocketsTCP();
        int limiteSuperior = Math.min(maxId, sockets.length - 1);
        int total = 0;

        for (int id = 0; id <= limiteSuperior; id++) {
            if (sockets[id] != null && sesiones.getSimulacionIniciada(id)) {
                total++;
            }
        }
        return total;
    }

    public ArrayList<String> getConnectedIPs() {
        return sesiones.getConnectedIPs();
    }

    public java.util.Map<String, Float> getLatenciaMediaPorIP() {
        return sesiones.getLatenciaMediaPorIP();
    }

    private synchronized void notificarSiTodosTerminaron() {
        if (totalSimulacionesIniciadas() == 0) {
            int clientes = getCantidadClientes();
            int maxGrupo = getTamMaxGrupo();

            String mensaje = String.format(
                    java.util.Locale.US,
                    "Fin simulación. N = %d, v= %d, latencia = %.4f ms",
                    clientes,
                    maxGrupo,
                    LatenciaMediaTotal
            );

            List<String> ultimos = EventHandler.read(1);
            if (ultimos.isEmpty() || !ultimos.get(0).equals(mensaje)) {
                // Calculamos el throughput y mostramos el mensaje
                tiempoFinThroughput = System.currentTimeMillis();
                tiempoSimulacionThroughput = Math.max(1L, tiempoFinThroughput - tiempoInicioThroughput);
                double throughput = paquetesRecibidosThroughput / (tiempoSimulacionThroughput / 1000.0);
                
                String mensajeFinal = String.format(
                    java.util.Locale.US,
                    "%s, paquetes recibidos = %d, throughput = %.2f paquetes/s",
                    mensaje,
                    paquetesRecibidosThroughput,
                    throughput

                );

                //System.out.println(mensajeFinal);
                EventHandler.append(mensajeFinal);
            }
        }
    }

    private synchronized void registrarPaqueteUDPThroughput() {
        paquetesRecibidosThroughput++;
        throughput_++;
    }
    private synchronized void resetThroughput() {
        throughput = throughput_;
        throughput_ = 0L;
    }

    public long getThroughput() {
        return throughput;
    }

}