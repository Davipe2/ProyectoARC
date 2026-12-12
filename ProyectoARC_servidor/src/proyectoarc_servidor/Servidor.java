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

public class Servidor {
    private int tam_max_grupo;
    private boolean activo;

    private final SesionesCliente sesiones;

    private final int puertoTCP;
    private final int puertoUDP;

    private ServerSocket serverSocket;
    private DatagramSocket socketUDP;
    private final ByteBuffer bufferUDPSalida = ByteBuffer.allocate(1024);

    // Buffers persistentes para operaciones del servidor
    private final byte[] arrayEntradaRegistros = new byte[1024];
    private final ByteBuffer bufferEntradaRegistros = ByteBuffer.wrap(arrayEntradaRegistros);

    private final byte[] arrayEntradaTCP = new byte[1024];
    private final ByteBuffer bufferEntradaTCP = ByteBuffer.wrap(arrayEntradaTCP);
    private final ByteBuffer bufferSalida = ByteBuffer.allocate(1024);

    public Servidor(int _v) {
        puertoTCP = 5000;
        puertoUDP = 7001;

        try {
            this.socketUDP = new DatagramSocket(this.puertoUDP);
        } catch (Exception e) {}

        activo = true;
        tam_max_grupo = _v;
        this.sesiones = new SesionesCliente(tam_max_grupo);

        // Filtros
        EventHandler.disable("UDP_IT");
        EventHandler.disable("UDP_ACK");
        EventHandler.disable("TCP_LAT");
    }

    public void run() throws IOException {
        try {
            conectarTCP();

            Thread hiloUDP = new Thread(this::bucleEscuchaUDP, "Hilo-UDP-Servidor");
            hiloUDP.start();

            Thread hiloRegistros = new Thread(this::bucleEscuchaRegistros, "Hilo-Registros-Servidor");
            hiloRegistros.start();

            bucleEscuchaTCP();
        } catch (IOException e) {
            if (activo) {
                System.err.println("Error de red en servidor: " + e.getMessage());
            }
        }
    }

    public void bucleEscuchaUDP() {
        byte[] bufferRecepcion = new byte[1024];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);

        try {
            while (activo) {
                socketUDP.receive(paqueteEntrante);

                bufferDecodificador.position(0);
                bufferDecodificador.limit(paqueteEntrante.getLength());
                TipoPaquete tipo = TipoPaquete.desdeId(bufferDecodificador.get());
                switch (tipo) {
                    case ITERACION -> {
                        PaqueteIteracion iter = new PaqueteIteracion();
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
                                sesiones.enviarPaqueteUDP(i, iter, bufferUDPSalida, socketUDP);
                            }
                        }

                        if (iter.coords != null && iter.coords.length >= 2) {
                            sesiones.setCoords(iter.id_origen, iter.coords[0], iter.coords[1]);
                        }
                    }
                    case RESPUESTA_ITERACION -> {
                        PaqueteRespuestaIteracion ack = new PaqueteRespuestaIteracion();
                        ack.LeerDe(bufferDecodificador);
                        if (EventHandler.accepts("UDP_ACK")) {
                            EventHandler.append("[UDP][ACK] Sending iteration acknowledgment to client " + ack.id_destino);
                        }
                        sesiones.enviarPaqueteUDP(ack.id_destino, ack, bufferUDPSalida, socketUDP);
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

                InputStream in = nuevoSocket.getInputStream();
                int bytes = in.read(arrayEntradaRegistros);

                if (bytes > 0) {
                    bufferEntradaRegistros.clear();
                    bufferEntradaRegistros.limit(bytes);

                    if (bufferEntradaRegistros.remaining() >= 1) {
                        TipoPaquete tipo = TipoPaquete.desdeId(bufferEntradaRegistros.get());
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

                            PaqueteRespuestaAcceso respuesta = new PaqueteRespuestaAcceso(
                                idAsignada,
                                solicitud.id_grupo,
                                tam_max_grupo,
                                puertoUDP,
                                solicitud.iniciar_al_conectar
                            );
                            sesiones.enviarPaqueteTCP(idAsignada, respuesta, bufferSalida);
                        } else {
                            nuevoSocket.close();
                        }
                    } else {
                        nuevoSocket.close();
                    }
                }
            } catch (IOException e) {
                System.err.println("Error procesando nuevo cliente: " + e.getMessage());
            }
        }
    }

    public void bucleEscuchaTCP() {
        while (activo) {
            try {
                Socket[] sockets = sesiones.getSocketsTCP();
                int maxId = sesiones.getMaxIdRegistrado();

                for (int id = 0; id <= maxId; id++) {
                    Socket socketTCP = sockets[id];
                    if (socketTCP == null || socketTCP.isClosed()) continue;

                    try {
                        InputStream entrada = sesiones.getStreamEntrada(id);
                        ByteBuffer bufCliente = sesiones.getBufferTCP(id);
                        if (bufCliente == null) continue;

                        if (entrada.available() > 0) {
                            int espacioLibre = bufCliente.remaining();
                            if (espacioLibre == 0) {
                                bufCliente.compact();
                                espacioLibre = bufCliente.remaining();
                            }

                            int leidos = entrada.read(bufCliente.array(), bufCliente.position(), espacioLibre);
                            if (leidos == -1) {
                                desconectarCliente(id);
                                continue;
                            }

                            if (leidos > 0) {
                                bufCliente.position(bufCliente.position() + leidos);
                            }

                            bufCliente.flip(); // Prepara para leer desde el inicio hasta el último byte recibido

                            while (bufCliente.hasRemaining()) {
                                int inicioPaquete = bufCliente.position();
                                byte idTipo = bufCliente.get();
                                TipoPaquete tipo;

                                try {
                                    tipo = TipoPaquete.desdeId(idTipo);
                                } catch (IllegalArgumentException e) {
                                    System.err.println("Tipo de paquete desconocido (" + idTipo + ") desde cliente " + id + ", cerrando conexion por desincronizacion");
                                    desconectarCliente(id);
                                    bufCliente.clear();
                                    break;
                                }

                                switch (tipo) {
                                    case LATENCIA -> {
                                        int payloadLen = PaqueteLatencia.TAM_PAQUETE - Byte.BYTES;
                                        if (bufCliente.remaining() < payloadLen) {
                                            bufCliente.position(inicioPaquete);
                                            break;
                                        }
                                        PaqueteLatencia lat = new PaqueteLatencia();
                                        lat.LeerDe(bufCliente);

                                        if (EventHandler.accepts("TCP_LAT")) {
                                            EventHandler.append("[TCP][LAT] Latency from client " + lat.id_origen
                                                    + ": " + lat.latencia);
                                        }
                                        sesiones.setLatencia(lat.id_origen, lat.latencia);
                                        if (lat.finSimulacion) sesiones.setFinSimulacion(lat.id_origen, true);
                                    }
                                    case CIERRE_SESION -> {
                                        sesiones.liberar(id);
                                        try {
                                            socketTCP.close();
                                        } catch (IOException ignored) {}
                                        bufCliente.position(bufCliente.limit());
                                    }
                                    default -> {
                                        desconectarCliente(id);
                                        bufCliente.clear();
                                        bufCliente.position(bufCliente.limit());
                                    }
                                }
                            }

                            // Conserva los bytes que no formaron un paquete completo y deja el buffer en modo escritura
                            bufCliente.compact();
                        }
                    } catch (IOException e) {
                        System.err.println("Cliente " + id + " desconectado abruptamente o error de socket: " + e.getMessage());
                        sesiones.liberar(id);
                        try {
                            socketTCP.close();
                        } catch (IOException ignored) {}
                    }
                }
                try {
                    Thread.sleep(5);
                } catch (InterruptedException ignored) {}
            } catch (Exception e) {
                System.err.println("Error inesperado en bucleEscuchaTCP: ");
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

        try {
            sesiones.enviarPaqueteTCP(id, new PaqueteCierreSesion(), bufferSalida);
        } catch (IOException e) {
            System.err.println("No se pudo enviar cierre al cliente: " + id);
        } finally {
            sesiones.liberar(id);
            try {
                socket.close();
            } catch (IOException ignored) {}
        }

        notificarActualizacionTamGrupo(grupo);
    }

    public void notificarActualizacionTamGrupo(int grupo) {
        if (grupo < 0) {
            return;
        }

        int tamActualGrupo = sesiones.getTamGrupo(grupo);
        PaqueteActualizacionTamGrupo actualizacion = new PaqueteActualizacionTamGrupo(tamActualGrupo);

        int inicio = grupo * tam_max_grupo;
        int fin = Math.min(inicio + tam_max_grupo, sesiones.getCapacidadActual());
        Socket[] sockets = sesiones.getSocketsTCP();

        for (int i = inicio; i < fin; i++) {
            if (sockets[i] != null) {
                try {
                    sesiones.enviarPaqueteTCP(i, actualizacion, bufferSalida);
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
        float[] lats = sesiones.getLatencias();
        Socket[] sockets = sesiones.getSocketsTCP();
        int maxId = sesiones.getMaxIdRegistrado();

        if (maxId < 0) {
            return 0.0f;
        }

        float suma = 0.0f;
        int contados = 0;
        for (int i = 0; i <= maxId; i++) {
            if (sockets[i] != null && !sesiones.getFinSimulacion(i)) {
                suma += lats[i];
                contados++;
            }
        }
        return (contados > 0) ? (suma / contados) : 0.0f;
    }
    
    public float getLatenciaMediaGrupo(int grupo) {
        int tamGrupo = sesiones.getTamGrupo(grupo);
        if (tamGrupo == 0) {
            return 0.0f;
        }

        float[] lats = sesiones.getLatencias();
        Socket[] sockets = sesiones.getSocketsTCP();
        int inicio = grupo * tam_max_grupo;
        int fin = Math.min(inicio + tam_max_grupo, lats.length);

        float suma = 0.0f;
        for (int i = inicio; i < fin; i++) {
            if (sockets[i] != null) {
                suma += lats[i];
            }
        }
        return suma / tamGrupo;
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
        if (firstId < 0 || lastId < 0 || firstId > lastId) {
            return 0;
        }

        int maxId = sesiones.getMaxIdRegistrado();
        if (maxId < 0 || firstId > maxId) {
            return 0;
        }

        int limiteSuperior = Math.min(lastId, maxId);
        Socket[] sockets = sesiones.getSocketsTCP();
        int enviados = 0;

        for (int i = firstId; i <= limiteSuperior; i++) {
            if (sockets[i] != null && !sesiones.getFinSimulacion(i)) {
                try {
                    sesiones.enviarPaqueteTCP(
                        i,
                        new PaqueteInicioSimulacion(sesiones.getTamGrupo(sesiones.getGrupo(i))),
                        bufferSalida
                    );
                    enviados++;
                } catch (IOException e) {
                    System.err.println("Error al enviar inicio de simulacion al cliente " + i + ": " + e.getMessage());
                }
            }
        }
        return enviados;
    }
}