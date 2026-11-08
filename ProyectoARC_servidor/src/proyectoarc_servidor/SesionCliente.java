package proyectoarc_servidor;

import paquetes.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;


import java.net.DatagramPacket;

public class SesionCliente {
    public final Socket socketTCP;
        
    public final int puertoUDP;

    public SesionCliente(Socket socketTCP, int puertoUDP) throws IOException {
        this.socketTCP = socketTCP;
        this.puertoUDP = puertoUDP;
    }

    // Método de envío: obtiene el stream al vuelo sin cerrar la conexión
    public void enviarPaqueteTCP(Paquete paquete, ByteBuffer bufferAux) throws IOException {
        bufferAux.clear();
        paquete.escribirEn(bufferAux);
        bufferAux.flip();

        OutputStream out = this.socketTCP.getOutputStream();
        out.write(bufferAux.array(), 0, bufferAux.limit());
        out.flush();
    }

    public InputStream getStreamEntrada () throws IOException {
        return socketTCP.getInputStream();
    }

    public void enviarPaqueteUDP(Paquete paquete, ByteBuffer bufferSalida, DatagramSocket socketUDP) throws IOException {
        // 1. Limpiamos punteros y serializamos el paquete con ByteBuffer
        bufferSalida.clear();
        paquete.escribirEn(bufferSalida);
        bufferSalida.flip();

        // 2. Envolvemos el array en un datagrama indicando dirección y puerto de destino
        DatagramPacket datagrama = new DatagramPacket(
            bufferSalida.array(),
            bufferSalida.limit(),
            socketTCP.getInetAddress(),     // La misma ip que la conectada por TCP
            puertoUDP
        );

        // 3. Emisión inmediata por la tarjeta de red
        socketUDP.send(datagrama);
    }
}