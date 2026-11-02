package proyectoarc_servidor;

import java.util.Scanner;

public class ProyectoARC_servidor {

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.print("Introduce el numero de clientes: ");
        int n = scanner.nextInt();

        System.out.print("Introduce el numero de vecinos: ");
        int v = scanner.nextInt();

        System.out.print("Introduce el numero de iteraciones: ");
        int i = scanner.nextInt();

        scanner.close();
        Servidor servidor = new Servidor(n, v, i);
        servidor.run();
    }
    
}
