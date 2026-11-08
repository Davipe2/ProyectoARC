
package proyectoarc_cliente;

public class ProyectoARC_cliente {

    public static void main(String[] args) {
        //ManagerCliente.run();
        try {
            // 1. Instanciar la clase gestora o cliente que implementa Runnable
            Cliente c = new Cliente();

            // 2. Envolver el Runnable en un Thread y arrancarlo
            Thread hiloEscucha = new Thread(c);
            hiloEscucha.start();

            System.out.println("Hilo de recepción arrancado y escuchando paquetes...");
            
            while(true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
}
