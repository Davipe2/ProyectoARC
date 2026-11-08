
package proyectoarc_cliente;

import paquetes.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;

// Imports para TCP
import java.net.Socket;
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
    private int respuestas;
    private float[] coords = new float[2];
    
    private boolean activo;
    
    private final int puertoUDP_local;
    private final int puertoTCP_servidor;
    private final int puertoUDP_servidor;
    private final String ip_servidor;

    private DatagramSocket socketUDP;

    private final byte[] arrayUDPEntrada = new byte[1024];
    private final ByteBuffer bufferUDPEntrada = ByteBuffer.wrap(arrayUDPEntrada);
    private final ByteBuffer bufferUDPSalida = ByteBuffer.allocate(1024);

    private Socket socket;
    private InputStream streamEntrada;
    private OutputStream streamSalida;

    private final byte[] arrayTCPEntrada = new byte[1024];
    private final ByteBuffer bufferTCPEntrada = ByteBuffer.wrap(arrayTCPEntrada);
    private final ByteBuffer bufferTCPSalida = ByteBuffer.allocate(1024);

    public Cliente () {
        puertoTCP_servidor = 5000;
        puertoUDP_local = 7000;
        ip_servidor = "127.0.0.1";
        // Inicialización del socket UDP local
        this.socketUDP = new DatagramSocket(this.puertoUdpLocal);
        activo = true;
        respuestas = 0;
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
        this.socket.connect(new InetSocketAddress(this.ip_servidor, this.puerto_servidor), 5000);

        // Desactiva el algoritmo de Nagle para enviar paquetes pequennos de inmediato sin latencia annadida
        this.socket.setTcpNoDelay(true);

        this.streamEntrada = this.socket.getInputStream();
        this.streamSalida = this.socket.getOutputStream();

        System.out.println("Conectado con exito a " + this.ip_servidor + ":" + getPuertoServidor());
        System.out.println("Puerto local asignado a este cliente: " + getPuertoLocal());
    }

    private boolean solicitarID() throws IOException {
        // Enviamos nuestra solicitud inicial (grupo 0 para nueva asignacion)
        enviarPaqueteTCP(new PaqueteSolicitudAcceso(0, this.puerto_udp_local));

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
        //this.puerto_udp_servidor = respuesta.puerto_udp_servidor;

        System.out.println("Registro completado con éxito. ID: " + this.id + " | Tamanno grupo: " + this.tam_grupo);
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
    
    // Bucle exclusivo para trafico rapido de simulacion entre clientes/servidor
    private void bucleEscuchaUDP() {
        byte[] bufferRecepcion = new byte[1024];
        ByteBuffer bufferDecodificador = ByteBuffer.wrap(bufferRecepcion);
        DatagramPacket paqueteEntrante = new DatagramPacket(bufferRecepcion, bufferRecepcion.length);

        try {
            while (activo && iteraciones != 0) {
                if(respuestas == 0)
                    enviarPaqueteUDP(new PaqueteIteracion(this.id, this.coords[0], this.coords[1]));
                
                // receive() bloquea este hilo sin afectar al hilo TCP
                socketUDP.receive(paqueteEntrante);

                bufferDecodificador.position(0);
                bufferDecodificador.limit(paqueteEntrante.getLength());

                TipoPaquete tipo = TipoPaquete.desdeId(bufferDecodificador.get());
                switch (tipo) {
                    case ITERACION -> {
                        PaqueteIteracion iter = new PaqueteIteracion();
                        iter.LeerDe(bufferDecodificador);
                        // Procesar coordenadas del vecino y enviar ACK de vuelta si procede
                        enviarPaqueteUDP(new PaqueteRespuestaIteracion(iter.id_origen));
                    }
                    case RESPUESTA_ITERACION -> {
                        PaqueteRespuestaIteracion ack = new PaqueteRespuestaIteracion();
                        ack.LeerDe(bufferDecodificador);
                        // Registrar confirmación de entrega
                        respuestas++;
                        if(respuestas >= tam_grupo) {
                            respuestas = 0;
                            iteraciones--;
                        }
                    }
                    default -> {}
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
    
    public synchronized void enviarPaqueteUDP(Paquete paquete, InetAddress destinoIp, int destinoPuerto) throws IOException {
    if (socketUDP == null || socketUDP.isClosed()) {
        throw new IOException("Socket UDP cerrado o no inicializado.");
    }

    // 1. Limpiamos punteros y serializamos el paquete con ByteBuffer
    bufferUdpSalida.clear();
    paquete.escribirEn(bufferUdpSalida);
    bufferUdpSalida.flip();

    // 2. Envolvemos el array en un datagrama indicando dirección y puerto de destino
    DatagramPacket datagrama = new DatagramPacket(
        bufferUdpSalida.array(),
        bufferUdpSalida.limit(),
        destinoIp,
        destinoPuerto
    );

    // 3. Emisión inmediata por la tarjeta de red
    socketUDP.send(datagrama);
}

    public Paquete recibirPaqueteUDP() throws IOException {
        if (socketUDP == null || socketUDP.isClosed()) {
            throw new IOException("Socket UDP no disponible.");
        }

        // 1. Preparamos el contenedor con el array de entrada
        DatagramPacket datagramaEntrante = new DatagramPacket(arrayUDPEntrada, arrayUDPEntrada.length);

        // 2. Bloquea hasta que un datagrama llegue a nuestro puerto local
        socketUDP.receive(datagramaEntrante);

        // 3. Ajustamos los limites del ByteBuffer al tamanno real recibido
        bufferUdpEntrada.position(0);
        bufferUdpEntrada.limit(datagramaEntrante.getLength());

        // 4. Extraemos el byte de cabecera y deserializamos el paquete correspondiente
        TipoPaquete tipo = TipoPaquete.desdeId(bufferUdpEntrada.get());

        switch (tipo) {
            case ITERACION -> {
                PaqueteIteracion paquete = new PaqueteIteracion();
                paquete.LeerDe(bufferUdpEntrada);
                return paquete;
            }
            case RESPUESTA_ITERACION -> {
                PaqueteRespuestaIteracion paquete = new PaqueteRespuestaIteracion();
                paquete.LeerDe(bufferUdpEntrada);
                return paquete;
            }
            default -> {
                System.err.println("Paquete UDP no soportado: " + tipo);
                return null;
            }
        }
    }

    public int getPuertoServidor() {
        return (socket != null && socket.isConnected()) ? socket.getPort() : -1;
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
}

