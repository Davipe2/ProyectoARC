package proyectoarc_servidor;

import paquetes.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;


public class SesionCliente {
    public final Socket socketTCP;
    //public final int puertoUdpCliente;

    public SesionCliente(Socket socketTCP) {
        this.socketTCP = socketTCP;
    }

    public InputStream getStreamEntrada() throws Exception {
        return this.socketTCP.getInputStream();
    }

    public OutputStream getStreamSalida() throws Exception {
        return this.socketTCP.getOutputStream();
    }

    // Método de envío: obtiene el stream al vuelo sin cerrar la conexión
    public synchronized void enviar(Paquete paquete, ByteBuffer bufferAux) throws Exception {
        if (socketTCP.isClosed()) {
            throw new Exception("Socket cerrado para cliente ");
        }

        bufferAux.clear();
        paquete.escribirEn(bufferAux);
        bufferAux.flip();

        OutputStream out = this.socketTCP.getOutputStream();
        out.write(bufferAux.array(), 0, bufferAux.limit());
        out.flush();
    }
}