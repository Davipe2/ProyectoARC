package proyectoarc_servidor;

import java.util.Scanner;

public class ProyectoARC_servidor {

    public static void main(String[] args) {
        Servidor servidor = new Servidor(10000, 10000, 1);
        try {
            servidor.run();
        } catch (Exception e) {
            System.err.println("Error en la conexion del servidor");
        }
    }
    
}
