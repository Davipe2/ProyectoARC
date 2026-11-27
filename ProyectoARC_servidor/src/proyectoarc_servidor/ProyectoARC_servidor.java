package proyectoarc_servidor;

import java.util.Scanner;
import ui.ServerUI;

public class ProyectoARC_servidor {

    public static void main(String[] args) {
        System.out.print("Arrancando el servidor... \n");
        int n = solicitarNumeroClientes();
        int v = solicitarNumeroVecinos();
        Servidor servidor = new Servidor(n,v);
        ServerUI ui = new ServerUI(servidor);
        ui.setVisible(true);
        
        try {
            servidor.run();
        } catch (Exception e) {
            System.err.println("Error en la conexion del servidor");
        }
    }
    
    public static int solicitarNumeroVecinos(){
        try{
            Scanner scanner = new Scanner(System.in);
            System.out.print("Ingrese el numero de vecinos por grupo (potencia de 2): ");
            int numeroVecinos = scanner.nextInt();
            return numeroVecinos;
        } catch (Exception e) {
            System.err.println("Error al leer el numero de vecinos: " + e.getMessage());
            return 0; // Retorna 0 en caso de error
        }
    }
    
    // Temporal, se eliminara en un futuro
    public static int solicitarNumeroClientes(){
        try{
            Scanner scanner = new Scanner(System.in);
            System.out.print("Ingrese el numero de clientes: ");
            int numeroVecinos = scanner.nextInt();
            return numeroVecinos;
        } catch (Exception e) {
            System.err.println("Error al leer el numero de clientes: " + e.getMessage());
            return 0; // Retorna 0 en caso de error
        }
    }
    
}
