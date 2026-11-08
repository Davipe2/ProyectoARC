
package proyectoarc_cliente;

public class ProyectoARC_cliente {

    public static void main(String[] args) {
        //ManagerCliente.run();
        try {
            // 1. Instanciar la clase gestora o cliente que implementa Runnable
            ManagerCliente manager = new ManagerCliente();
            System.out.println("Arrancando el ManagerCliente...");
            manager.run();

            
            
            while(true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
}
