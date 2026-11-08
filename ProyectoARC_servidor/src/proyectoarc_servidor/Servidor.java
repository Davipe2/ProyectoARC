package proyectoarc_servidor;

import paquetes.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;


public class Servidor {
    private int n;
    private int i;
    private int v;
    private int latencia_total;

    private ServerSocket serverSocket;
    private SesionCliente[] sesiones;

    private final int puerto;

    // Buffers persistentes para operaciones del servidor
    private final byte[] arrayEntrada = new byte[1024];
    private final ByteBuffer bufferEntrada = ByteBuffer.wrap(arrayEntrada);
    private final ByteBuffer bufferSalida = ByteBuffer.allocate(1024);
    
    public Servidor(int _n, int _v, int _i){
        puerto = 5000;
        sesiones = new SesionCliente[10];
        activo = true;
        n= _n;
        v = _v;
        i = _i;    
    }
        
    public void run() throws IOException {
        conectarTCP();
        //conectarUDP();
    }
        
    public void conectarTCP() throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(puerto));
        System.out.println("Servidor TCP esperando clientes en puerto " + puerto);

        int idContador = 0;

        // Bucle lineal: acepta a los clientes uno a uno sin crear hilos adicionales
        while (idContador < n) {
            try {
                Socket socketCliente = serverSocket.accept();
                socketCliente.setTcpNoDelay(true);

                InputStream streamEntrada = socketCliente.getInputStream();

                // Leemos la solicitud de acceso obligatoria que envía el cliente al entrar
                int bytesLeidos = streamEntrada.read(arrayEntrada);
                if (bytesLeidos > 0) {
                    bufferEntrada.position(0);
                    bufferEntrada.limit(bytesLeidos);

                    TipoPaquete tipoPaquete = TipoPaquete.desdeId(bufferEntrada.get());

                    switch (tipoPaquete) {
                        case SOLICITUD_ACCESO -> {
                            PaqueteSolicitudAcceso solicitud = new PaqueteSolicitudAcceso();
                            solicitud.LeerDe(bufferEntrada);

                            int idAsignada = idContador++;
                            sesiones[idAsignada] = new SesionCliente(socketCliente);

                            System.out.println("Registrado cliente " + idAsignada + " (Grupo " + 0 + ")");

                            // Respondemos inmediatamente confirmando el acceso
                            PaqueteRespuestaAcceso respuesta = new PaqueteRespuestaAcceso(
                                idAsignada,
                                0,
                                10, // tam_grupo
                                7000,                   // puerto_udp_servidor
                                false                   // No iniciar todavía hasta que estén todos
                            );
                            sesiones[idAsignada].enviar(respuesta, bufferSalida);
                        }
                            
                        case RESPUESTA_ACCESO -> {;}
                        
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
            } catch (IllegalArgumentException e) {
                System.err.println("Error de protocolo con el cliente entrante: " + e.getMessage());
                cerrarSocketSeguro(socketCliente);
            } catch (IOException e) {
                System.err.println("Error de comunicacion con un cliente: " + e.getMessage());
                cerrarSocketSeguro(socketCliente);
            }
        }
    }

    private void cerrarSocketSeguro(Socket s) {
        if (s != null && !s.isClosed()) {
            try {
                s.close();
            } catch (IOException ignored) {}
        }
    }
}