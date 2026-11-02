
package proyectoarc_cliente;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ThreadLocalRandom;


public class Cliente implements Runnable{
    private int puerto = 5000;
    private int id;
    private int vecinos;
    private int grupo;
    private int iteraciones;
    private int[] coords = new int[2];

    @Override
    public void run(){
        String ip_server = "127.0.0.1";
        try(DatagramSocket socket_cliente = new DatagramSocket()){
            String mensaje = "Hola";
            byte[] bufferEntrada = mensaje.getBytes();
            InetAddress direccionServidor = InetAddress.getByName(ip_server);
            DatagramPacket paquete = new DatagramPacket(bufferEntrada, bufferEntrada.length, direccionServidor, puerto);
            //System.out.println("c");
            socket_cliente.send(paquete);
            
            byte[] bufferSalida = new byte[1024];
            DatagramPacket paqueteRecibido = new DatagramPacket(bufferSalida, bufferSalida.length);
            socket_cliente.receive(paqueteRecibido);
            
            String mensajeid = new String(paqueteRecibido.getData(), 0, paqueteRecibido.getLength());
            this.id = Integer.parseInt(mensajeid);
            System.out.println("Soy el cliente " + this.id + " y estoy en el grupo " + this.id/this.vecinos);
            
        }
        catch(Exception e){
            System.out.println("Ha ocurrido un error");
        }
    }
    public Cliente(int v, int i){
        vecinos = v;
        iteraciones = i;
    }
    
    public void setId(int id) {
        this.id = id;
    }
    
    public void generateCoords() {
        this.coords[0] = ThreadLocalRandom.current().nextInt(-50,50);
        this.coords[1] = ThreadLocalRandom.current().nextInt(-50,50);
    }
    
    public int getId() {
        return id;
    }

    public int[] getCoords() {
        return coords;
    }
}

