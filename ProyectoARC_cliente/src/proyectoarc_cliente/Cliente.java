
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

import java.util.concurrent.locks.ReentrantLock;

public class Cliente implements Runnable {
    private int id;
    private int id_grupo;
    private volatile int tam_grupo;
    private int iteraciones;
    private int respuestas;
    private float[] coords = new float[2];
    private final ReentrantLock lockTCP = new ReentrantLock();
    private final ReentrantLock lockUDP = new ReentrantLock();
    private InetAddress direccionServidor;
    
    private final boolean randomCoords = false;
    private final boolean continousCoords = true;
    private final float coords_step = 0.0025f;
    
    private volatile boolean activo;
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
        this.ip_servidor = ip_servidor;
        activo = true;
        respuestas = 0;
        coords = generateRandomCoords();
    }

    @Override
    public void run() {
        Thread hiloUDP = null;
        try {
            conectar();

            if (!solicitarID()) {
                System.err.println("No se pudo completar el registro en el servidor.");
                return;
            }

            hiloUDP = Thread.ofVirtual()
                    .name("Hilo-UDP-" + this.id)
                    .start(this::bucleEscuchaUDP);

            bucleEscuchaTCP();

        } catch (IOException e) {
            if (activo) {
                System.err.println("Error de red en cliente: " + e.getMessage());
            }
        } catch (Exception e) {
            System.err.println("Error inesperado en cliente: " + e.getMessage());
        } finally {
            cerrarRecursos();
            if (hiloUDP != null) {
                try {
                    hiloUDP.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    public void conectar() throws IOException {
        lockTCP.lock();
        try {
            if (this.socket != null && !this.socket.isClosed() && this.socket.isConnected()) {
                return;
            }

            this.direccionServidor = InetAddress.getByName(this.ip_servidor);

            this.socketUDP = new DatagramSocket();
            this.puertoUDP_local = this.socketUDP.getLocalPort();

            this.socket = new Socket();
            this.socket.connect(new InetSocketAddress(this.direccionServidor, this.puertoTCP_servidor), 5000);
            this.socket.setTcpNoDelay(true);

            this.streamEntrada = this.socket.getInputStream();
            this.streamSalida = this.socket.getOutputStream();
        } finally {
            lockTCP.unlock();
        }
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
                        System.out.println("Actualizacion de tamaño de grupo: " + this.tam_grupo);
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
    /* 
    // Bucle exclusivo para trafico UDP de simulacion entre clientes/servidor
    private void bucleEscuchaUDP() {
        final long TIMEOUT_ITERACION_NS = 5_000_000_000L; // 5000 ms
        byte[] bufferRecepcion = new byte[1024];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);
        boolean enviado = false;
        long latencia_iteracion_inicio = 0;

        try {
            socketUDP.setSoTimeout(200);
            while (activo) {

                if (!iniciarSimulacion) {
                    try { Thread.sleep(10); } catch (InterruptedException ignored) {}
                    continue;
                }

                if (!enviado && iteraciones != 0) {
                    updateCoords();
                    enviarPaqueteUDP(new PaqueteIteracion(this.id, this.coords[0], this.coords[1]));
                    latencia_iteracion_inicio = System.nanoTime();
                    respuestas = 0;
                    enviado = true;
                }

                // receive() bloquea este hilo sin afectar al hilo TCP
                try {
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
                            // Registrar confirmacion de entrega solo si hay iteracion en curso
                            if (enviado) {
                                respuestas++;
                            }
                            break;
                        }
                        default: break;
                    }
                } catch (SocketTimeoutException e) {
                    // Sin datagramas en esta ventana corta; se evalua el temporizador de 5000 ms abajo
                }

                if(iteraciones != 0) {
                    if (enviado) {
                        long transcurrido = System.nanoTime() - latencia_iteracion_inicio;
                        if (respuestas >= tam_grupo - 1 || transcurrido >= TIMEOUT_ITERACION_NS) {
                            enviado = false;
                            respuestas = 0;
                            iteraciones--;
                            enviarPaqueteTCP(new PaqueteLatencia(this.id, transcurrido / 1000000.0f));
                            if (transcurrido >= TIMEOUT_ITERACION_NS) {
                                System.out.println("Cliente " + this.id + ": Timeout (5000 ms), avanzando. Quedan: " + iteraciones + " iteraciones");
                            }
                        }
                    }
                }
                else {
                    System.out.println("Cliente " + this.id + ": Iteraciones terminadas");
                    break;
                }
            }

            // Conversion a milisegundos
            // Bucle para escucha post fin de iteracion (poco util)
            socketUDP.setSoTimeout(5000);
            while (activo) {
                try {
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
                } catch (SocketTimeoutException e) {
                    System.out.println("Cliente " + this.id + ": Timeout final, cerrando bucle UDP");
                    break;
                }
            } 
        } catch (IOException e) {
            if (activo) System.err.println("Error UDP: " + e.getMessage());
        }
    } */

        // Bucle exclusivo para trafico UDP de simulacion entre clientes/servidor
    private void bucleEscuchaUDP() {
        final long TIMEOUT_ITERACION_NS = 5_000_000_000L; // 5000 ms
        byte[] bufferRecepcion = new byte[1024];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);
        boolean enviado = false;
        long latencia_iteracion_inicio = 0;
        boolean avisoFinImpreso = false;

        try {
            socketUDP.setSoTimeout(200);
            while (activo) {

                if (iniciarSimulacion && !enviado && iteraciones != 0) {
                    updateCoords();
                    enviarPaqueteUDP(new PaqueteIteracion(this.id, this.coords[0], this.coords[1]));
                    latencia_iteracion_inicio = System.nanoTime();
                    respuestas = 0;
                    enviado = true;
                }

                // receive() bloquea este hilo sin afectar al hilo TCP
                try {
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
                            // Registrar confirmacion de entrega solo si hay iteracion en curso
                            if (enviado) {
                                respuestas++;
                            }
                            break;
                        }
                        default: break;
                    }
                } catch (SocketTimeoutException e) {
                    // Sin datagramas en esta ventana corta; se evalua el temporizador de 5000 ms abajo
                }

                if (iniciarSimulacion && iteraciones != 0 && enviado) {
                    long transcurrido = System.nanoTime() - latencia_iteracion_inicio;
                    boolean esTimeout = transcurrido >= TIMEOUT_ITERACION_NS;

                    if (respuestas >= tam_grupo - 1 || esTimeout) {
                        enviado = false;
                        respuestas = 0;
                        if (iteraciones > 0) {
                            iteraciones--;
                        }

                        enviarPaqueteTCP(new PaqueteLatencia(this.id, transcurrido / 1000000.0f, iteraciones == 0));

                        if (esTimeout) {
                            System.out.println("Cliente " + this.id + ": Timeout (5000 ms), avanzando. Quedan: " + iteraciones + " iteraciones");
                        }
                    }
                } else if (iniciarSimulacion && iteraciones == 0 && !avisoFinImpreso) {
                    System.out.println("Cliente " + this.id + ": Iteraciones terminadas");
                    avisoFinImpreso = true;
                }
            }
        } catch (IOException e) {
            if (activo) System.err.println("Error UDP: " + e.getMessage());
        }
    }

    public void enviarPaqueteTCP(Paquete paquete) throws IOException {
        lockTCP.lock();
        try {
            bufferTCPSalida.clear();
            paquete.escribirEn(bufferTCPSalida);
            bufferTCPSalida.flip();

            streamSalida.write(bufferTCPSalida.array(), 0, bufferTCPSalida.limit());
            streamSalida.flush();
        } finally {
            lockTCP.unlock();
        }
    }  
    
    public void enviarPaqueteUDP(Paquete paquete) throws IOException {
        lockUDP.lock();
        try {
            if (socketUDP == null || socketUDP.isClosed()) {
                throw new IOException("Socket UDP cerrado o no inicializado.");
            }

            bufferUDPSalida.clear();
            paquete.escribirEn(bufferUDPSalida);
            bufferUDPSalida.flip();

            DatagramPacket datagrama = new DatagramPacket(
                bufferUDPSalida.array(),
                bufferUDPSalida.limit(),
                direccionServidor,
                puertoUDP_servidor
            );

            socketUDP.send(datagrama);
        } finally {
            lockUDP.unlock();
        }
    }

    public int getPuertoServidor() {
        return (socket != null && socket.isConnected()) ? socket.getPort() : -1;
    }

    public int getIteracionesRestantes() {
        return iteraciones;
    }

    public void setIteraciones(int iteraciones) {
        this.iteraciones = iteraciones;
    }

    public int getPuertoLocal() {
        return (socket != null && socket.isConnected()) ? socket.getLocalPort() : -1;
    }

    private void cerrarRecursos() {
        activo = false;
        try {
            if (this.socket != null && !this.socket.isClosed()) {
                this.socket.close();
            }
        } catch (IOException ignored) {}

        if (this.socketUDP != null && !this.socketUDP.isClosed()) {
            this.socketUDP.close();
        }
        System.out.println("Cliente " + this.id + " desactivado y recursos liberados.");
    }
    
    public void updateCoords() {
        coords = randomCoords ? generateRandomCoords() : generateContinousCoords();
    }
    private float[] generateRandomCoords() {
        return new float[] { (float) Math.random(), (float) Math.random() };
    }
    
    private float[] generateContinousCoords() {
        float[] temp_coords = new float[2];
        temp_coords[0] = coords[0] + coords_step * (Math.random() < 0.5 ? -1 : 1);
        temp_coords[1] = coords[1] + coords_step * (Math.random() < 0.5 ? -1 : 1);
        temp_coords[0] = Math.max(0, Math.min(temp_coords[0], 1));
        temp_coords[1] = Math.max(0, Math.min(temp_coords[1], 1));
        return temp_coords;
    }
}

