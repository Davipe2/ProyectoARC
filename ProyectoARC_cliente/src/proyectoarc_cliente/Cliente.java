
package proyectoarc_cliente;

import paquetes.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Random;

// Imports para TCP
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.InetSocketAddress;

// Imports para UDP
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class Cliente implements Runnable {
    private int id;
    private int id_grupo;
    private int tam_grupo;
    private int iteraciones;
    private int iteraciones_ini;
    private int respuestas;
    private float latencia_total;
    private float[] coords = new float[2];
    
    private final boolean randomCoords = false;
    private final boolean continousCoords = true;
    private final float coords_step = 0.0025f;
    
    private boolean enviar_latencia_por_iteracion = true;
    
    private boolean activo;
    private volatile boolean iniciarSimulacion;
    
    private final int puertoTCP_servidor;
    private final String ip_servidor;
    
    private int puertoUDP_local;
    private int puertoUDP_servidor = 0;

    private DatagramSocket socketUDP;

    //private final byte[] arrayUDPEntrada = new byte[1024];
    //private final ByteBuffer bufferUDPEntrada = ByteBuffer.wrap(arrayUDPEntrada);
    private final ByteBuffer bufferUDPSalida = ByteBuffer.allocate(1024);

    private Socket socket;
    private InputStream streamEntrada;
    private OutputStream streamSalida;

    private final byte[] arrayTCPEntrada = new byte[1024];
    private final ByteBuffer bufferTCPEntrada = ByteBuffer.wrap(arrayTCPEntrada);
    private final ByteBuffer bufferTCPSalida = ByteBuffer.allocate(1024);

    public Cliente (String ip_servidor) {
        this.puertoTCP_servidor = 5000;
        //puertoUDP_local = 7000;
        latencia_total = 0.0f;
        this.ip_servidor = ip_servidor;
        // Inicializacion del socket UDP local
        try {
        this.socketUDP = new DatagramSocket();
        this.puertoUDP_local = this.socketUDP.getLocalPort();
        } catch (Exception e) {}
        activo = true;
        respuestas = 0;
        generateRandomCoords();
    }

    @Override
    public void run() {
        try {
            // 1. Establecer conexion de transporte
            conectar();

            // 2. Fase de Solicitar ID sincrona: solicitar acceso y esperar repuesta del servidor
            if (!solicitarID()) {
                System.err.println("No se pudo completar el registro en el servidor.");
                return;
            }
            
            // 3. Arrancamos el hilo dedicado exclusivamente a escuchar datagramas UDP
            Thread hiloUDP = new Thread(this::bucleEscuchaUDP, "Hilo-UDP-" + this.id);
            hiloUDP.start();

            // 4. Fase asincrona: una vez registrados, escuchamos eventos del servidor
            bucleEscuchaTCP();

        } catch (IOException e) {
            if (activo) {
                System.err.println("Error de red en cliente: " + e.getMessage());
            }
        } catch (Exception e) {
            System.err.println("Error inesperado en cliente: " + e.getMessage());
        } finally {
            cerrarRecursos();
        }
    }
    
    public synchronized void conectar() throws IOException {
        if (this.socket != null && !this.socket.isClosed() && this.socket.isConnected()) {
            return; // Ya esta activo
        }

        this.socket = new Socket();
        // Conexion con timeout para evitar que el hilo se quede colgado indefinidamente
        this.socket.connect(new InetSocketAddress(this.ip_servidor, this.puertoTCP_servidor), 5000);

        // Desactiva el algoritmo de Nagle para enviar paquetes pequennos de inmediato sin latencia annadida
        this.socket.setTcpNoDelay(true);

        this.streamEntrada = this.socket.getInputStream();
        this.streamSalida = this.socket.getOutputStream();

        //System.out.println("Conectado con exito a " + this.ip_servidor + ":" + getPuertoServidor());
        //System.out.println("Puerto local asignado a este cliente: " + getPuertoLocal());
    }

    private boolean solicitarID() throws IOException {
        // Enviamos nuestra solicitud inicial (grupo 0 para nueva asignacion)
        enviarPaqueteTCP(new PaqueteSolicitudAcceso(0, this.puertoUDP_local, false));

        // Lectura bloqueante acotada a la respuesta directa del servidor
        int bytesLeidos = streamEntrada.read(arrayTCPEntrada);
        if (bytesLeidos == -1) {
            return false;
        }

        bufferTCPEntrada.position(0);
        bufferTCPEntrada.limit(bytesLeidos);

        TipoPaquete tipo = TipoPaquete.desdeId(bufferTCPEntrada.get());
        if (tipo != TipoPaquete.RESPUESTA_ACCESO) {
            System.err.println("Protocolo corrupto: se esperaba RESPUESTA_ACCESO pero llego " + tipo);
            return false;
        }

        PaqueteRespuestaAcceso respuesta = new PaqueteRespuestaAcceso();
        respuesta.LeerDe(bufferTCPEntrada);

        // Guardamos la configuracion asignada
        this.id = respuesta.id_asignada;
        this.tam_grupo = respuesta.tam_grupo;
        this.id_grupo = id / tam_grupo;
        this.puertoUDP_servidor = respuesta.puerto_udp_servidor;

        System.out.println("Registro completado con éxito. ID: " + this.id + " | Id grupo: " + this.id_grupo + " | Puerto local: " + getPuertoLocal());
        return true;
    }
    
    private void bucleEscuchaTCP() throws IOException {
        while (activo) {
            int bytesLeidos = streamEntrada.read(arrayTCPEntrada);
            if (bytesLeidos == -1) {
                System.out.println("El servidor cerro la conexion TCP.");
                break;
            }

            bufferTCPEntrada.position(0);
            bufferTCPEntrada.limit(bytesLeidos);

            while (bufferTCPEntrada.hasRemaining()) {
                TipoPaquete tipoPaquete = TipoPaquete.desdeId(bufferTCPEntrada.get());

                switch (tipoPaquete) {
                    case INICIO_SIMULACION -> {
                        PaqueteInicioSimulacion inicio = new PaqueteInicioSimulacion();
                        inicio.LeerDe(bufferTCPEntrada);
                        this.tam_grupo = inicio.tam_grupo;
                        System.out.println("Simulacion iniciada. Tamanno de grupo confirmado: " + this.tam_grupo);
                        // Aqui se despierta o arranca la rutina de iteraciones UDP
                        iniciarSimulacion = true;
                    }

                    case ACTUALIZACION_TAM_GRUPO -> {
                        PaqueteActualizacionTamGrupo actualizacion = new PaqueteActualizacionTamGrupo();
                        actualizacion.LeerDe(bufferTCPEntrada);
                        this.tam_grupo = actualizacion.tam_grupo;
                        System.out.println("Actualizacion de topologia: nuevo tamanno de grupo = " + this.tam_grupo);
                    }

                    case CIERRE_SESION -> {
                        PaqueteCierreSesion cierre = new PaqueteCierreSesion();
                        cierre.LeerDe(bufferTCPEntrada);
                        System.out.println("Orden de apagado recibida desde el servidor");
                        this.activo = false;
                    }

                    default -> {
                        System.err.println("Paquete no esperado en el canal de eventos: " + tipoPaquete);
                        bufferTCPEntrada.position(bufferTCPEntrada.limit());
                    }
                }
            }
        }
    }
    
    // Bucle exclusivo para trafico UDP de simulacion entre clientes/servidor
    private void bucleEscuchaUDP() {
        byte[] bufferRecepcion = new byte[1024];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);
        boolean enviado = false;
        boolean tiempo = false;
        long latencia_inicio = 0;
        long latencia_iteracion_inicio = 0;
        try {
            socketUDP.setSoTimeout(500);
            while (activo) {
                
                if (!iniciarSimulacion) {
                try { Thread.sleep(10); } catch (InterruptedException ignored) {}
                continue;
                }
                
                if(!enviado && iteraciones != 0) {
                    if(randomCoords)
                        generateRandomCoords();
                    else if (continousCoords)
                        updateCoords();
                    enviarPaqueteUDP(new PaqueteIteracion(this.id, this.coords[0], this.coords[1]));
                    latencia_iteracion_inicio = System.nanoTime();
                    enviado = true;
                    if (!tiempo) {
                        latencia_inicio = System.nanoTime();
                        tiempo = true;
                    }
                }
                // receive() bloquea este hilo sin afectar al hilo TCP
                try{
                    socketUDP.receive(paqueteEntrante);

                    bufferDecodificador.position(0);
                    bufferDecodificador.limit(paqueteEntrante.getLength());

                    TipoPaquete tipo = TipoPaquete.desdeId(bufferDecodificador.get());
                    switch (tipo) {
                        case ITERACION: {
                            PaqueteIteracion iter = new PaqueteIteracion();
                            iter.LeerDe(bufferDecodificador);
                            // Procesar coordenadas del vecino y enviar ACK de vuelta si procede
                            enviarPaqueteUDP(new PaqueteRespuestaIteracion(iter.id_origen));
                            break;
                        }
                        case RESPUESTA_ITERACION: {
                            PaqueteRespuestaIteracion ack = new PaqueteRespuestaIteracion();
                            ack.LeerDe(bufferDecodificador);
                            // Registrar confirmación de entrega
                            respuestas++;
                            if (respuestas >= tam_grupo - 1) {
                                enviado = false;
                                respuestas = 0;
                                iteraciones--;
                                if(enviar_latencia_por_iteracion)
                                    enviarPaqueteTCP(new PaqueteLatencia(this.id, (System.nanoTime() - latencia_iteracion_inicio) / 1000000.0f));

                                //System.out.println("Cliente " + this.id + ": Recibidas respuestas, quedan: " + iteraciones + " iteraciones");
                            }
                            break;
                        }
                        default:
                            break;
                    }
                }
                catch (SocketTimeoutException e) {
                    if (enviado && iteraciones > 0) {
                    enviado = false;
                    respuestas = 0;
                    iteraciones--;
                    System.out.println("Cliente " + this.id + ": Timeout (paquete perdido), avanzando. Quedan: " + iteraciones + " iteraciones");
                    }
                }
                if(iteraciones == 0) break;
            }

            // Conversion a milisegundos 
            this.latencia_total = (System.nanoTime() - latencia_inicio) / 1000000.0f;
            System.out.println("Cliente " + this.id + ": Iteraciones terminadas");

            if(!enviar_latencia_por_iteracion)
            enviarPaqueteTCP(new PaqueteLatencia(this.id, this.latencia_total/iteraciones_ini));
            
            socketUDP.setSoTimeout(5000);
            while (activo) {
                try{    
                    socketUDP.receive(paqueteEntrante);
                    bufferDecodificador.position(0);
                    bufferDecodificador.limit(paqueteEntrante.getLength());
                    TipoPaquete tipo = TipoPaquete.desdeId(bufferDecodificador.get());
                    switch (tipo) {
                        case ITERACION: {
                            PaqueteIteracion iter = new PaqueteIteracion();
                            iter.LeerDe(bufferDecodificador);
                            // Procesar coordenadas del vecino y enviar ACK de vuelta si procede
                            enviarPaqueteUDP(new PaqueteRespuestaIteracion(iter.id_origen));
                            break;
                        }
                        default:
                            break;
                    }
                }
            
                catch (SocketTimeoutException e) {
                    System.out.println("Cliente " + this.id + ": Timeout final, cerrando bucle UDP");
                    break;
                }
            }
        } catch (IOException e) {
            if (activo) System.err.println("Error UDP: " + e.getMessage());
        }
    }

    public synchronized void enviarPaqueteTCP(Paquete paquete) throws IOException {

        // 1. Limpiamos punteros del buffer de salida
        bufferTCPSalida.clear();

        // 2. El paquete escribe su id y sus campos en el buffer
        paquete.escribirEn(bufferTCPSalida);

        // 3. Ajustamos limit a la posicion actual y volvemos position a 0
        bufferTCPSalida.flip();

        // 4. Enviamos exactamente los bytes escritos
        streamSalida.write(bufferTCPSalida.array(), 0, bufferTCPSalida.limit());
        streamSalida.flush(); // Asegura la salida inmediata hacia la tarjeta de red
    }    
    
    public synchronized void enviarPaqueteUDP(Paquete paquete) throws IOException {
        if (socketUDP == null || socketUDP.isClosed()) {
            throw new IOException("Socket UDP cerrado o no inicializado.");
        }
        
        // 1. Limpiamos punteros y serializamos el paquete con ByteBuffer
        bufferUDPSalida.clear();
        paquete.escribirEn(bufferUDPSalida);
        bufferUDPSalida.flip();
        
        // 2. Envolvemos el array en un datagrama indicando dirección y puerto de destino
        DatagramPacket datagrama = new DatagramPacket(
            bufferUDPSalida.array(),
            bufferUDPSalida.limit(),
            InetAddress.getByName(ip_servidor),
            puertoUDP_servidor
        );
        
        // 3. Emisión inmediata por la tarjeta de red
        socketUDP.send(datagrama);
    }

    public int getPuertoServidor() {
        return (socket != null && socket.isConnected()) ? socket.getPort() : -1;
    }

    public int getIteracionesRestantes() {
        return iteraciones;
    }

    public void setIteraciones(int iteraciones) {
        this.iteraciones = iteraciones;
        this.iteraciones_ini = iteraciones;
    }

    public int getPuertoLocal() {
        return (socket != null && socket.isConnected()) ? socket.getLocalPort() : -1;
    }

    private void cerrarRecursos() {
        activo = false;
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {}
        System.out.println("Cliente " + this.id + " desactivo y recursos liberados.");
    }
    
    private void generateRandomCoords() {
        coords[0] = (float)Math.random();
        coords[1] = (float)Math.random();
    }
    
    private void updateCoords() {
        coords[0] += coords_step * (Math.random() < 0.5 ? -1 : 1);
        coords[1] += coords_step * (Math.random() < 0.5 ? -1 : 1);
        coords[0] = Math.max(0, Math.min(coords[0], 1));
        coords[1] = Math.max(0, Math.min(coords[1], 1));
    }
}

