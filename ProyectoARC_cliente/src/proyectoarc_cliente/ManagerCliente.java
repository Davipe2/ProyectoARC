
package proyectoarc_cliente;

import java.util.Scanner;



public class ManagerCliente {

    private Scanner scanner;

    
    public ManagerCliente(){
        this.scanner = new Scanner(System.in);
    };

    public void run() {
        String ipServidor = solicitarIPServidor();
        int numeroClientes = solicitarNumeroClientes();
        int iteraciones = solicitarIteraciones();
        crearClientes(ipServidor, numeroClientes, iteraciones);
    }

    public String solicitarIPServidor() {
        System.out.print("Ingrese la IP del servidor (ej. 192.168.1.40): ");
        return scanner.next();
    }

    public void crearClientes(String ipServidor, int n, int i) {
        for (int j = 0; j < n; j++) {
            Cliente c = new Cliente(ipServidor);
            c.setIteraciones(i);
            new Thread(c).start();
            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
        }
    }
    
    public int solicitarNumeroClientes(){
        try{
            System.out.print("Ingrese el numero de clientes a crear: ");
            int numeroClientes = scanner.nextInt();
            return numeroClientes;
        } catch (Exception e) {
            System.err.println("Error al leer el numero de clientes: " + e.getMessage());
            return 0; // Retorna 0 en caso de error
        }
    }
    public int solicitarIteraciones(){
        try{
            System.out.print("Ingrese el numero de iteraciones: ");
            int iteraciones = scanner.nextInt();
            return iteraciones;
        } catch (Exception e) {
            System.err.println("Error al leer el numero de iteraciones: " + e.getMessage());
            return 0; // Retorna 0 en caso de error
        }
    }
}

