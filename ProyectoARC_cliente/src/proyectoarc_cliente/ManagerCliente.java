
package proyectoarc_cliente;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;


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
        try (Socket socketInicial = new Socket(host, puerto)) {
            PrintWriter salida = new PrintWriter(socketInicial.getOutputStream(), true);
            BufferedReader entrada = new BufferedReader(new InputStreamReader(socketInicial.getInputStream()));
            salida.println("Manager se ha conectado con el servidor");
            int n = Integer.parseInt(entrada.readLine());
            int v = Integer.parseInt(entrada.readLine());
            int i = Integer.parseInt(entrada.readLine());
            System.out.println(entrada.readLine());
            crearClientes(n,v,i);
        }
        catch(Exception e){
            System.out.println("Ha ocurrido un error con el manager");
        }                
    }
}

