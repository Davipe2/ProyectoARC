
package proyectoarc_cliente;

import java.util.Scanner;



public class ManagerCliente {

    private Scanner scanner;

    
    public ManagerCliente(){
        this.scanner = new Scanner(System.in);
    };

    public void run() {
        int numeroClientes = solicitarNumeroClientes();
        int iteraciones = solicitarIteraciones();
        crearClientes(numeroClientes , iteraciones);
    }
    
    public void crearClientes(int n, int i){
        for(int j = 0; j < n; j++) {
            Cliente c = new Cliente();
            c.setIteraciones(i);
            Thread hilo = new Thread(c);
            hilo.start();
            try {
            Thread.sleep(50); }
            catch (Exception e) {}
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

