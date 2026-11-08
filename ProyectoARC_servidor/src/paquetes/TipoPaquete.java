/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Enum.java to edit this template
 */
package paquetes;

public enum TipoPaquete {
    SOLICITUD_ACCESO(1),
    RESPUESTA_ACCESO(2),
    INICIO_SIMULACION(3),
    CIERRE_SESION(4),
    ITERACION(5),
    RESPUESTA_ITERACION(6),
    LATENCIA(7),
    ACTUALIZACION_TAM_GRUPO(8);
    
    private final int id;
    
    TipoPaquete(int id) {
        this.id = id;
    }
    
    public int getId() {
        return id;
    }

    // Identificar paquete a partir de su número
    public static TipoPaquete desdeId(int id) {
        for (TipoPaquete tipo : TipoPaquete.values()) {
            if (tipo.getId() == id) {
                return tipo;
            }
        }
        throw new IllegalArgumentException(
            "Tipo de paquete desconocido: " + id
        );
    }
}
