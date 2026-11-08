
package proyectoarc_cliente;
/* 
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ThreadLocalRandom;
import java.nio.ByteBuffer;*/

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

    private boolean conectado;
    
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
        try { 
         conectar();
        } catch (Exception e) {
            return;
        }
        conectado = true;
    }

    @Override
    public void run() {
        try {
            while (conectado) {
                int bytesLeidos = streamEntrada.read(arrayEntrada);
                if (bytesLeidos == -1) {
                    break;
                }

                bufferEntrada.position(0);
                bufferEntrada.limit(bytesLeidos);

                while (bufferEntrada.hasRemaining()) {
                    byte tipoPaquete = bufferEntrada.get();

                    switch (tipoPaquete) {
                        case 2 -> {
                            PaqueteRespuestaAcceso paquete = new PaqueteRespuestaAcceso();
                            paquete.LeerDe(bufferEntrada);
                            System.out.println("Paquete de respuesta de acceso recibido");
                        }
                        default -> {
                            System.err.println("Tipo de paquete desconocido recibido: " + tipoPaquete);
                            bufferEntrada.position(bufferEntrada.limit());
                        }
                    }
                }
            }
        } catch (Exception e) {
            if (conectado) {
                System.err.println("Error en la conexión: " + e.getMessage());
            }
        }
    }

    public synchronized void conectar() throws Exception {
        if (this.socket != null && !this.socket.isClosed() && this.socket.isConnected()) {
            return; // Ya está conectado
        }

        this.socket = new Socket();
        // Conexión con timeout para evitar que el hilo se quede colgado indefinidamente
        this.socket.connect(new InetSocketAddress(this.ip_servidor, this.puerto_servidor), 5000);

        // Desactiva el algoritmo de Nagle para enviar paquetes pequeños de inmediato sin latencia añadida
        this.socket.setTcpNoDelay(true);

        this.streamEntrada = this.socket.getInputStream();
        this.streamSalida = this.socket.getOutputStream();

        System.out.println("Conectado con éxito a " + this.ip_servidor + ":" + getPuertoServidor());
        System.out.println("Puerto local asignado a este cliente: " + getPuertoLocal());
    }

    public int getPuertoServidor() {
        return (socket != null && socket.isConnected()) ? socket.getPort() : -1;
    }

    public int getPuertoLocal() {
        return (socket != null && socket.isConnected()) ? socket.getLocalPort() : -1;
    }


    private void cerrarRecursos() {
        conectado = false;
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (Exception ignored) {}
        System.out.println("Cliente " + this.id + " desconectado y recursos liberados.");
    }
}

