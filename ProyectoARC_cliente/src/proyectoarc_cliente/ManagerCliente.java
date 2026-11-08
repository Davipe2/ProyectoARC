
package proyectoarc_cliente;
/*
import java.net.Socket;
import java.io.DataInputStream;
import java.io.DataOutputStream;


public class ManagerCliente {

    public static void crearClientes(int n, int v, int i){
        for(int j = 0; j < n; j++) {
            Thread hilo = new Thread(new Cliente(v,i));
            hilo.start();
        }
    }
    
    public ManagerCliente(){
        
    };
    
    public static void run(){
        int puerto = 5000;
        String host = "127.0.0.1";
        try (Socket socketInicial = new Socket(host, puerto);
        DataOutputStream salida = new DataOutputStream(socketInicial.getOutputStream());
        DataInputStream entrada = new DataInputStream(socketInicial.getInputStream())   
        ){
            
            salida.writeUTF("Manager se ha conectado con el servidor.");
            int n = entrada.readInt();
            int v = entrada.readInt();
            int i = entrada.readInt();
            System.out.println(entrada.readUTF());
            crearClientes(n,v,i);
        }
        catch(Exception e){
            System.out.println("Ha ocurrido un error con el manager");
        }                
    }
}

*/