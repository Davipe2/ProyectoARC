
package proyectoarc_cliente;

import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ManagerCliente {

    private Scanner scanner;

    public ManagerCliente() {
        this.scanner = new Scanner(System.in);
    }

    public void run() {
        String ipLoopback = "";
        String ipServidor = solicitarIPServidor();
        if(ipServidor.equals("127.0.0.1"))
            ipLoopback = solicitarIPLoopback();

        int numeroClientes = solicitarNumeroClientes();
        int iteraciones = solicitarIteraciones();

        crearClientes(ipServidor, ipLoopback, numeroClientes, iteraciones);
    }

    public String solicitarIPServidor() {
        System.out.print("Ingrese la IP del servidor: ");
        return scanner.next();
    }

    private String solicitarIPLoopback() {
        System.out.print("Ingrese IP loopback (opcional, ENTER para omitir): ");
        scanner.nextLine(); // Consumir el salto de línea pendiente

        String ip = scanner.nextLine().trim();

        return ip.isEmpty() ? "" : ip;
    }

    public void crearClientes(String ipServidor, String ipLoopback, int n, int i) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int j = 0; j < n; j++) {
                Cliente c = new Cliente(ipServidor, ipLoopback);
                c.setIteraciones(i);
                executor.submit(c);

                try {
                    Thread.sleep(25);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    public int solicitarNumeroClientes() {
        try {
            System.out.print("Ingrese el numero de clientes a crear: ");
            return scanner.nextInt();
        } catch (Exception e) {
            System.err.println("Error al leer el numero de clientes: " + e.getMessage());
            return 0;
        }
    }

    public int solicitarIteraciones() {
        try {
            System.out.print("Ingrese el numero de iteraciones: ");
            return scanner.nextInt();
        } catch (Exception e) {
            System.err.println("Error al leer el numero de iteraciones: " + e.getMessage());
            return 0;
        }
    }
}
