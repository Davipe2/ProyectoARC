
package proyectoarc_cliente;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ThreadLocalRandom;
import java.nio.ByteBuffer;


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
            String mensaje = "Cliente solicitando ID";
            byte[] bufferSalida = mensaje.getBytes();
            InetAddress direccionServidor = InetAddress.getByName(ip_server);
            DatagramPacket paquete = new DatagramPacket(bufferSalida, bufferSalida.length, direccionServidor, puerto);
            socket_cliente.send(paquete);
            
            byte[] bufferEntrada = new byte[1024];
            DatagramPacket paqueteRecibido = new DatagramPacket(bufferEntrada, bufferEntrada.length);
            socket_cliente.receive(paqueteRecibido);
            
            String mensajeid = new String(paqueteRecibido.getData(), 0, paqueteRecibido.getLength());
            this.id = Integer.parseInt(mensajeid);
            System.out.println("Soy el cliente " + this.id + " y estoy en el grupo " + this.id/this.vecinos);
            int confirmaciones = 0;
            for(int j = 0; j < this.iteraciones; j++){
                generateCoords();
                ByteBuffer buffer = ByteBuffer.allocate(8);
                buffer.putInt(this.coords[0]);
                buffer.putInt(this.coords[1]);
                byte[] bufferCoords = buffer.array();
                DatagramPacket paqueteCoords = new DatagramPacket(bufferCoords, bufferCoords.length, direccionServidor, puerto);
                socket_cliente.send(paqueteCoords);
                confirmaciones = 0;
                while(confirmaciones < this.vecinos){
                    DatagramPacket paqueteRecibidoVecino = new DatagramPacket(bufferEntrada, bufferEntrada.length);
                    socket_cliente.receive(paqueteRecibidoVecino);
                    String mensajeVecino = new String(paqueteRecibidoVecino.getData(), 0, paqueteRecibidoVecino.getLength());
                    System.out.println("Cliente " + this.id + " ha recibido las coordenadas del vecino " + mensajeVecino);
                }
            }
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

