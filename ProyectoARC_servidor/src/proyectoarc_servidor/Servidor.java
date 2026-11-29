package proyectoarc_servidor;

import paquetes.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;

import java.util.BitSet;
import java.util.ArrayList;

// Imports para UDP
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;


public class Servidor {
    private int n;
    private int v;
    private int tam_max_grupo = 10;
    private float latencia_total = 0.0f;
    private int latenciasRecibidas = 0;
    private boolean activo;

    private final ArrayList<float[]> coordsClientes = new ArrayList<>();
    private final float[] latencias = new float[100];
    private int latenciasIndex = 0;
    private int count = 0; // Cuántas muestras válidas llevas (de 0 a 100)


    private volatile boolean inicioSimulacion = false;
    private ArrayList<SesionCliente> sesiones = new ArrayList<SesionCliente>();
    BitSet ocupacion = new BitSet();

    private final int puertoTCP;
    private final int puertoUDP;

    private ServerSocket serverSocket;
    private DatagramSocket socketUDP;
    private final ByteBuffer bufferUDPSalida = ByteBuffer.allocate(1024);

    // Buffers persistentes para operaciones del servidor
    private final byte[] arrayEntrada = new byte[1024];
    private final ByteBuffer bufferEntrada = ByteBuffer.wrap(arrayEntrada);
    private final ByteBuffer bufferSalida = ByteBuffer.allocate(1024);
    
    public Servidor(int _n, int _v){
        puertoTCP = 5000;
        puertoUDP = 7001;
        
        try {
        this.socketUDP = new DatagramSocket(this.puertoUDP);
        } catch (Exception e) {}
        
        activo = true;
        n= _n;
        v = _v;
        tam_max_grupo = _v;
        
        //Filtros
        EventHandler.disable("UDP_IT");
        EventHandler.disable("UDP_ACK");
        EventHandler.disable("TCP_LAT");
    }
    
    /*
    public Servidor(){
        puertoTCP = 5000;
        puertoUDP = 7001;
        sesiones = new ArrayList<SesionCliente>();
        
        try {
        this.socketUDP = new DatagramSocket(this.puertoUDP);
        } catch (Exception e) {}
        
        activo = true;   
    }
    */
    public void run() throws IOException {
        try {
            // Establecer conexion TCP
            conectarTCP();
                        
            // Bucle UDP de escucha
            
            Thread hiloUDP = new Thread(this::bucleEscuchaUDP, "Hilo-UDP-Servidor");
            hiloUDP.start();

            // Bucle de registros de nuevos clientes
            Thread hiloRegistros = new Thread(this::bucleEscuchaRegistros, "Hilo-Registros-Servidor");
            hiloRegistros.start();
            
            // Bucle TCP de escucha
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
                // receive() bloquea este hilo sin afectar al hilo TCP
                // El receive lo quita del socket?
                socketUDP.receive(paqueteEntrante);
                
                bufferDecodificador.position(0);
                bufferDecodificador.limit(paqueteEntrante.getLength());
                TipoPaquete tipo = TipoPaquete.desdeId(bufferDecodificador.get());
                switch (tipo) {
                    case ITERACION -> {
                        PaqueteIteracion iter = new PaqueteIteracion();
                        iter.LeerDe(bufferDecodificador);
                        // Reenvio de las iteraciones
                        int inicio = (iter.id_origen & ~(tam_max_grupo - 1));
                        
                        //System.out.println("Recibido de: " + iter.id_origen + " enviando a su grupo");
                        if(EventHandler.accepts("UDP_IT"))
                            EventHandler.append("[UDP][IT] Received iteration from client " + iter.id_origen + ", redirecting to group members");
                        for (int i = inicio; i < inicio + tam_max_grupo; i++) {
                            if(i != iter.id_origen && ocupacion.get(i))
                                sesiones.get(i).enviarPaqueteUDP(iter, bufferUDPSalida, socketUDP);
                        }
                        actualizarCoordenadas(iter.id_origen, iter.coords);
                    }
                    case RESPUESTA_ITERACION -> {
                        PaqueteRespuestaIteracion ack = new PaqueteRespuestaIteracion();
                        ack.LeerDe(bufferDecodificador);
                        // Reenvio de ack
                        if(EventHandler.accepts("UDP_ACK"))
                            EventHandler.append("[UDP][ACK] Sending iteration acknowledgment to client " + ack.id_destino);
                        sesiones.get(ack.id_destino).enviarPaqueteUDP(ack, bufferUDPSalida, socketUDP);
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
                int bytes = in.read(arrayEntrada);

                if (bytes > 0) {
                    bufferEntrada.position(0);
                    bufferEntrada.limit(bytes);

                    TipoPaquete tipo = TipoPaquete.desdeId(bufferEntrada.get());
                    if (tipo == TipoPaquete.SOLICITUD_ACCESO) {
                        PaqueteSolicitudAcceso solicitud = new PaqueteSolicitudAcceso();
                        solicitud.LeerDe(bufferEntrada);

                        int idAsignada = ocupacion.nextClearBit(solicitud.id_grupo * tam_max_grupo);
                        SesionCliente sesion = new SesionCliente(nuevoSocket, solicitud.puerto_udp_cliente);
                        for(int i = sesiones.size(); i < idAsignada; i++)
                            sesiones.add(null);
                        sesiones.add(sesion);
                        
                        ocupacion.set(idAsignada);

                        if(EventHandler.accepts("TCP_REG"))
                            EventHandler.append("[TCP][REG] Registered client ID " + idAsignada);

                        // Responde inmediatamente con la confirmación de acceso
                        PaqueteRespuestaAcceso respuesta = new PaqueteRespuestaAcceso(
                            idAsignada,
                            solicitud.id_grupo, 
                            tam_max_grupo,
                            puertoUDP,
                            solicitud.iniciar_al_conectar
                        );
                        sesion.enviarPaqueteTCP(respuesta, bufferSalida);
                    } else {
                        nuevoSocket.close();
                    }
                }
            } catch (IOException e) {
                System.err.println("Error procesando nuevo cliente: " + e.getMessage());
            }
            try {
                if (!inicioSimulacion && ocupacion.cardinality() >= n) {
                    for (int i = 0; i < n; i++) 
                        sesiones.get(i).enviarPaqueteTCP(new PaqueteInicioSimulacion(this.tam_max_grupo), bufferSalida);
                    inicioSimulacion = true;
                }
            } catch (IOException e) {
                System.err.println("Error al iniciar la simulacion: " + e.getMessage());
            }
            
        }
    }
    public void bucleEscuchaTCP() {
        try {

            while (activo) {
                
                // -------------------------------------------------------------
                // 2. REVISION DE PAQUETES DE CLIENTES YA CONECTADOS
                // -------------------------------------------------------------
                for (int id = 0; id < ocupacion.cardinality(); id++) {
                    SesionCliente sesion = sesiones.get(id);
                    if (!ocupacion.get(id) || sesion.socketTCP.isClosed()) continue;
                    try {
                        if (sesion.getStreamEntrada().available() > 0) {
                            int leidos = sesion.getStreamEntrada().read(arrayEntrada);
                            if (leidos == -1) {
                                //sesion.cerrar();
                                continue;
                            }

                            bufferEntrada.position(0);
                            bufferEntrada.limit(leidos);

                            while (bufferEntrada.hasRemaining()) {
                                TipoPaquete tipo = TipoPaquete.desdeId(bufferEntrada.get());
                                switch (tipo) {
                                    case LATENCIA -> {
                                        PaqueteLatencia lat = new PaqueteLatencia();
                                        lat.LeerDe(bufferEntrada);
                                        
                                        if(EventHandler.accepts("TCP_LAT"))
                                            EventHandler.append("[TCP][LAT] Latency from client " + lat.id_origen + ": " + lat.latencia);
                                        //latencia_total += lat.latencia;
                                        addLatencia(lat.latencia);
                                        //latenciasRecibidas++;

                                        //EventHandler.append("[TCP][LAT] Total latency: " + latencia_total/ocupacion.cardinality());
                                        //ogHandler.append("[TCP][LAT] Received latencies: " + latenciasRecibidas);
                                    }
                                    case CIERRE_SESION -> {
                                        //PaqueteCierreSesion cierre = new PaqueteCierreSesion();
                                        //cierre.LeerDe(bufferEntrada);
                                        //System.out.println("Cliente " + cierre.id + " solicito desconexión");
                                        //sesion.cerrar();
                                    }
                                    default -> bufferEntrada.position(bufferEntrada.limit());
                                }
                            }
                        }
                    } catch (IOException e) {
                        //sesion.cerrar();
                    }
                }

                // Pequeña pausa de cortesía para no saturar la CPU cuando la red está inactiva
                try {
                    Thread.sleep(5);
                } catch (InterruptedException ignored) {}
            }

        } catch (Exception e) {
            System.err.println("Fallo al inicializar serverSocket: " + e.getMessage());
        }
    }

    private void cerrarSocketSeguro(Socket s) {
        if (s != null && !s.isClosed()) {
            try {
                s.close();
            } catch (IOException ignored) {}
        }
    }
    
    public void setV(int _v){
        tam_max_grupo = _v;
    }

    public void addLatencia(float valor) {
        latencias[latenciasIndex] = valor;
        latenciasIndex = (latenciasIndex + 1) % latencias.length;
        if (count < latencias.length) {
            count++;
        }
    }

    public float getLatenciaMedia() {
        if (count == 0) {
            return 0.0f;
        }

        float latenciaTotal = 0.0f;
        for (int i = 0; i < count; i++) {
            latenciaTotal += latencias[i];
        }

        return latenciaTotal / count;
    }

    public int getCantidadClientes() {
        return ocupacion.cardinality();
    }

    public int getTamMaxGrupo() {
        return tam_max_grupo;
    }

    public ArrayList<Integer> getOcupacion() {
        ArrayList<Integer> clientes = new ArrayList<>();
        if (tam_max_grupo <= 0 || ocupacion.isEmpty()) {
            return clientes;
        }

        int limite = ocupacion.length();
        for (int inicio = 0; inicio < limite; inicio += tam_max_grupo) {
            int fin = Math.min(inicio + tam_max_grupo, limite);
            clientes.add(ocupacion.get(inicio, fin).cardinality());
        }
        return clientes;
        
    }

    public void actualizarCoordenadas(int idCliente, float[] coords) {
        while (coordsClientes.size() <= idCliente) {
            coordsClientes.add(null);
        }

        coordsClientes.set(idCliente, coords);
    }

    public ArrayList<float[]> getCoordsClientes() {
        return coordsClientes;
    }

}