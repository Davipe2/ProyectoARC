
package proyectoarc_cliente;

import paquetes.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;

// Imports para TCP
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.InetSocketAddress;

// Imports para UDP
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantLock;

public class Cliente implements Runnable {
    private int id;
    private int id_grupo = 0;
    private volatile int tam_grupo;
    private volatile int iteraciones;
    private int iteraciones_ini;
    private float[] coords = new float[2];
    boolean iniciar_al_conectar;
    private final ReentrantLock lockTCP = new ReentrantLock();
    private final ReentrantLock lockUDP = new ReentrantLock();
    
    // Coordenadas para el calculo de coordenadas
    private final boolean randomCoords = false;
    private final float coords_step = 0.0025f;
    
    // Variables de control global
    private volatile boolean activo;
    private volatile boolean iniciarSimulacion;
    
    // IPs y puertos
    private InetAddress direccionServidor;
    private String ip_loopback;

    private final int puertoTCP_servidor;
    private final String ip_servidor;
    
    private int puertoUDP_local;
    private int puertoUDP_servidor = 0;

    // Control UDP
    private DatagramSocket socketUDP;
    private DatagramPacket datagramaSalida;

    private final ByteBuffer bufferUDPSalida = ByteBuffer.allocate(1024);

    // Control TCP
    private Socket socket;
    private InputStream streamEntrada;
    private OutputStream streamSalida;

    private final byte[] arrayTCPEntrada = new byte[1024];
    private final ByteBuffer bufferTCPEntrada = ByteBuffer.wrap(arrayTCPEntrada);
    private final ByteBuffer bufferTCPSalida = ByteBuffer.allocate(1024);

    public Cliente (String ip_servidor, String ip_loopback, boolean iniciarSimulacion) {
        this.puertoTCP_servidor = 5000;
        this.ip_servidor = ip_servidor;
        activo = true;
        generateRandomCoords();
        this.ip_loopback = ip_loopback;
        this.iniciar_al_conectar = iniciarSimulacion;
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
            this.socketUDP.setReceiveBufferSize(4*1024);
            this.socketUDP.setSendBufferSize(4*1024);

            this.socket = new Socket();
            if(!ip_loopback.isBlank())
                socket.bind(new InetSocketAddress(this.ip_loopback, 0));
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
        enviarPaqueteTCP(new PaqueteSolicitudAcceso(0, this.puertoUDP_local, iniciar_al_conectar));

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
        this.puertoUDP_servidor = respuesta.puerto_udp_servidor;

        // Inicializamos el canal UDP
        datagramaSalida = new DatagramPacket(
            bufferUDPSalida.array(),
            0,
            direccionServidor,
            puertoUDP_servidor
        );

        // Empezamos la simulacion si iniciamos la conectar
        iniciarSimulacion = respuesta.iniciarSimulacion;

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
                        iteraciones = iteraciones_ini;
                    }

                    case ACTUALIZACION_TAM_GRUPO -> {
                        PaqueteActualizacionTamGrupo actualizacion = new PaqueteActualizacionTamGrupo();
                        actualizacion.LeerDe(bufferTCPEntrada);
                        this.tam_grupo = actualizacion.tam_grupo;
                    }

                    case CIERRE_SESION -> {
                        PaqueteCierreSesion cierre = new PaqueteCierreSesion();
                        cierre.LeerDe(bufferTCPEntrada);
                        System.out.println("Orden de apagado recibida desde el servidor");
                        cerrarRecursos();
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
        final long TIMEOUT_ITERACION_NS = 20_000_000_000L;

        byte[] bufferRecepcion = new byte[1024];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);

        boolean enviado = false;
        boolean avisoFinImpreso = false;
        long inicioIteracion = 0;
        int respuestas = 0;

        //Variables para calcular la latencia media total para la gráfica final
        double sumaLatenciaMediaTotal = 0.0;
        int cuentaLatenciaMediaTotal = 0;
        float latenciaMediaTotal = 0.0f;

        try {
            socketUDP.setSoTimeout(500);

            while (activo) {
                // Iniciar una nueva iteracion
                if (iniciarSimulacion && !enviado && iteraciones != 0) {
                    updateCoords();

                    respuestas = 0;
                    enviarPaqueteUDP(new PaqueteIteracion(this.id, coords[0], coords[1]));

                    inicioIteracion = System.nanoTime();
                    enviado = true;
                }

                // Recepcion de datagramas
                try {
                    paqueteEntrante.setLength(bufferRecepcion.length);
                    socketUDP.receive(paqueteEntrante);

                    bufferDecodificador.position(0);
                    bufferDecodificador.limit(paqueteEntrante.getLength());

                    TipoPaquete tipo =
                            TipoPaquete.desdeId(bufferDecodificador.get());

                    switch (tipo) {
                        case ITERACION -> {
                            PaqueteIteracion iter = new PaqueteIteracion();
                            iter.LeerDe(bufferDecodificador);
                            enviarPaqueteUDP(new PaqueteRespuestaIteracion(iter.id_origen));
                        }

                        case RESPUESTA_ITERACION -> {
                            PaqueteRespuestaIteracion ack = new PaqueteRespuestaIteracion();
                            ack.LeerDe(bufferDecodificador);
                            if (enviado) respuestas++;
                        }

                        default -> {}
                    }

                } catch (SocketTimeoutException ignored) {
                    // Se utiliza para recuperar el control y comprobar el timeout
                }

                // Comprobar si la iteración ha terminado
                if (iniciarSimulacion && enviado) {

                    long transcurrido = System.nanoTime() - inicioIteracion;

                    boolean completadaPorACK = respuestas >= tam_grupo - 1;
                    boolean esTimeout = !completadaPorACK
                            && transcurrido >= TIMEOUT_ITERACION_NS;

                    if (completadaPorACK || esTimeout) {

                        enviado = false;
                        respuestas = 0;

                        if (iteraciones > 0) {
                            iteraciones--;
                        }

                        enviarPaqueteTCP(new PaqueteLatencia( this.id, transcurrido / 1_000_000.0f, iteraciones == 0));

                        //Calculamos valores para la gráfica final de latencia media total
                        sumaLatenciaMediaTotal += (transcurrido / 1_000_000.0f);
                        cuentaLatenciaMediaTotal++;
                        latenciaMediaTotal = (float) (sumaLatenciaMediaTotal / cuentaLatenciaMediaTotal);
                        if (esTimeout) {
                            /*
                            System.out.println("Cliente " + id + ": Timeout (5000 ms), avanzando. Quedan: " +
                                iteraciones + " iteraciones");*/
                        }
                    }
                }

                // Avisar cuando se han terminado las iteraciones
                if (iniciarSimulacion && iteraciones == 0 && !avisoFinImpreso) {
                    System.out.println("Cliente " + id + ": Iteraciones terminadas");

                    avisoFinImpreso = true;
                    iniciarSimulacion = false;
                    enviado = false;
                }
            }

        } catch (IOException e) {
            if (activo) {
                System.err.println("Error UDP: " + e.getMessage());
            }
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

            datagramaSalida.setData(bufferUDPSalida.array(), 0, bufferUDPSalida.limit());

            socketUDP.send(datagramaSalida);
        } finally {
            lockUDP.unlock();
        }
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
            if (this.socket != null && !this.socket.isClosed()) {
                this.socket.close();
            }
        } catch (IOException ignored) {}

        if (this.socketUDP != null && !this.socketUDP.isClosed()) {
            this.socketUDP.close();
        }
        System.out.println("Cliente " + this.id + " desactivado y recursos liberados");
    }
    
    public void updateCoords() {
        if(randomCoords)
            generateRandomCoords();
        else
            generateContinousCoords();
    }
    private void generateRandomCoords() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        coords[0] = random.nextFloat();
        coords[1] = random.nextFloat();
    }
    private void generateContinousCoords() {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        coords[0] += coords_step * (random.nextBoolean() ? 1 : -1);
        coords[1] += coords_step * (random.nextBoolean() ? 1 : -1);

        coords[0] = Math.max(0, Math.min(coords[0], 1));
        coords[1] = Math.max(0, Math.min(coords[1], 1));
    }
}

