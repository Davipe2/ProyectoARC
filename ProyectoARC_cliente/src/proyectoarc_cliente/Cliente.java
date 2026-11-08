
package proyectoarc_cliente;

import paquetes.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;


public class Cliente implements Runnable {
    private int id;
    private int id_grupo;
    private int tam_grupo;
    private int iteraciones;
    private float[] coords = new float[2];

    private boolean activo;
    
    private final int puerto_servidor;
    private final String ip_servidor;
    private Socket socket;
    private InputStream streamEntrada;
    private OutputStream streamSalida;

    private final byte[] arrayEntrada = new byte[1024];
    private final ByteBuffer bufferEntrada = ByteBuffer.wrap(arrayEntrada);
    private final ByteBuffer bufferSalida = ByteBuffer.allocate(1024);

    public Cliente () {
        puerto_servidor = 5000;
        ip_servidor = "127.0.0.1";
        activo = true;
    }

    @Override
    public void run() {
        try { 
         conectar();
        } catch (Exception e) {
            System.out.println("Conexion fallida");
            return;
        }
        try { 
            enviarPaquete(new PaqueteSolicitudAcceso(0, 7000));
        } catch (Exception e) {
            System.out.println("No se pudo enviar el paquete solicitud");
            return;
        }
        try {
            while (activo) {
                int bytesLeidos = streamEntrada.read(arrayEntrada);
                if (bytesLeidos == -1) {
                    break;
                }

                bufferEntrada.position(0);
                bufferEntrada.limit(bytesLeidos);

                while (bufferEntrada.hasRemaining()) {
                    TipoPaquete tipoPaquete = TipoPaquete.desdeId(bufferEntrada.get());

                    switch (tipoPaquete) {
                        case SOLICITUD_ACCESO -> {;}
                            
                        case RESPUESTA_ACCESO -> {
                            PaqueteRespuestaAcceso paquete = new PaqueteRespuestaAcceso();
                            paquete.LeerDe(bufferEntrada);
                            System.out.println("Paquete de respuesta de acceso recibido");
                        }
                        
                        case INICIO_SIMULACION -> {;}
                            
                        case CIERRE_SESION -> {;}

                        case ITERACION -> {;}

                        case RESPUESTA_ITERACION -> {;}

                        case LATENCIA -> {;}

                        case ACTUALIZACION_TAM_GRUPO -> {;}

                        default ->
                            throw new IllegalArgumentException("Tipo de paquete no reconocido");
                    }
                }
            }
            
        } catch (Exception e) {
            if (activo) {
                System.err.println("Error en la conexión: " + e.getMessage());
            }
        }
    }

    public synchronized void enviarPaquete(Paquete paquete) throws Exception {
    if (streamSalida == null || socket == null || socket.isClosed()) {
        throw new Exception("No se puede enviar el paquete: el socket no está activo");
    }

    // 1. Limpiamos punteros del buffer de salida
    bufferSalida.clear();

    // 2. El paquete escribe su id y sus campos en el buffer
    paquete.escribirEn(bufferSalida);

    // 3. Ajustamos limit a la posición actual y volvemos position a 0
    bufferSalida.flip();

    // 4. Enviamos exactamente los bytes escritos
    streamSalida.write(bufferSalida.array(), 0, bufferSalida.limit());
    streamSalida.flush(); // Asegura la salida inmediata hacia la tarjeta de red
    }    
    
    public synchronized void conectar() throws Exception {
        if (this.socket != null && !this.socket.isClosed() && this.socket.isConnected()) {
            return; // Ya está activo
        }

        this.socket = new Socket();
        // Conexión con timeout para evitar que el hilo se quede colgado indefinidamente
        this.socket.connect(new InetSocketAddress(this.ip_servidor, this.puerto_servidor), 5000);

        // Desactiva el algoritmo de Nagle para enviar paquetes pequeños de inmediato sin latencia añadida
        this.socket.setTcpNoDelay(true);

        this.streamEntrada = this.socket.getInputStream();
        this.streamSalida = this.socket.getOutputStream();

        System.out.println("activo con éxito a " + this.ip_servidor + ":" + getPuertoServidor());
        System.out.println("Puerto local asignado a este cliente: " + getPuertoLocal());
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
        } catch (Exception ignored) {}
        System.out.println("Cliente " + this.id + " desactivo y recursos liberados.");
    }
}

