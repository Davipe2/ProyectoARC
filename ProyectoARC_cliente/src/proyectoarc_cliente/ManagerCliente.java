
package proyectoarc_cliente;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.Scanner;



public class ManagerCliente {

    

    
    public ManagerCliente(){};


    public static void crearClientes(int n){
        for(int j = 0; j < n; j++) {
            Thread hilo = new Thread(new Cliente());
            hilo.start();
        }
    }
    
    public void run() {
        int numeroClientes = solicitarNumeroClientes();
        crearClientes(numeroClientes);
    }
    public int solicitarNumeroClientes(){
        try(Scanner scanner = new Scanner(System.in)) {
            System.out.print("Ingrese el numero de clientes a crear: ");
            int numeroClientes = scanner.nextInt();
            return numeroClientes;
        } catch (Exception e) {
            System.err.println("Error al leer el numero de clientes: " + e.getMessage());
            return 0; // Retorna 0 en caso de error
        }
    }
}

