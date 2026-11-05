package proyectoarc_servidor;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.ServerSocket;
import java.net.Socket;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;


public class Servidor {
        private int n;
        private int i;
        private int v;
        private int latencia_total;
        private int puerto = 5000;
        
        public Servidor(int _n, int _v, int _i){
            n= _n;
            v = _v;
            i = _i;    
        }
         
        public void run(){
            conectarTCP();
            conectarUDP();
        }
        

        public void conectarTCP(){
            try(ServerSocket socketServidorInicio = new ServerSocket(puerto)){
                System.out.println("Servidor esperando respuesta");
                try
                (
                Socket socketCliente = socketServidorInicio.accept();
                DataOutputStream salida = new DataOutputStream(socketCliente.getOutputStream());
                DataInputStream entrada = new DataInputStream(socketCliente.getInputStream())
                )
                {
                    String mensaje = entrada.readUTF();
                    System.out.println(mensaje);
                    System.out.println("El servidor TCP ha sido iniciado en el puerto " + (puerto));
                    salida.writeInt(n);
                    salida.writeInt(v);
                    salida.writeInt(i);
                    salida.writeUTF("Numero de clientes, vecinos por grupo e iteraciones enviados por servidor");
                }
            }
            catch(Exception e){
                System.out.println("Ha ocurrido un error");
                } 
        }
        
        public void conectarUDP(){
            try(DatagramSocket socketServidor = new DatagramSocket(puerto)){
                System.out.println("El servidor UDP ha sido iniciado en el puerto " + (puerto));
                byte[] bufferSalida = new byte[1024];
                for(int k = 0;k < n;k++)
                {
                    DatagramPacket paqueteRecibido = new DatagramPacket(bufferSalida, bufferSalida.length);
                    //System.out.println(k-10);
                    socketServidor.receive(paqueteRecibido);

                    String mensajeudp = new String(paqueteRecibido.getData(), 0, paqueteRecibido.getLength());
                    System.out.println(mensajeudp);

                    String mensaje_id = String.valueOf(k);
                    byte[] bufferEntrada = mensaje_id.getBytes();

                    InetAddress ip_cliente = paqueteRecibido.getAddress();
                    int puerto_cliente = paqueteRecibido.getPort();

                    DatagramPacket paqueteId = new DatagramPacket(bufferEntrada, bufferEntrada.length, ip_cliente, puerto_cliente);
                    socketServidor.send(paqueteId);
                }
            }
            catch(Exception e){
                System.out.println("Ha ocurrido un error"); 
            }
        }
    }