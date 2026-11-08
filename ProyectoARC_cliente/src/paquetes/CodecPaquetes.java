/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package paquetes;

import java.nio.ByteBuffer;

public class CodecPaquetes {
    
    public static Paquete decodificar(byte[] datos) {
        
        ByteBuffer buffer = ByteBuffer.wrap(datos);
        
        // Leer el identificador del paquete
        byte id = buffer.get();
        
        // Identificar el tipo mediante enum
        TipoPaquete tipo = TipoPaquete.desdeId(id);
        
        Paquete paquete;
        
        // Creamos objeto
        switch (tipo) {
            case SOLICITUD_ACCESO ->
                paquete = new PaqueteSolicitudAcceso();
                
            case RESPUESTA_ACCESO ->
                paquete = new PaqueteRespuestaAcceso();
            
            case INICIO_SIMULACION ->
                paquete = new PaqueteInicioSimulacion();
                
            case CIERRE_SESION ->
                paquete = new PaqueteCierreSesion();

            case ITERACION ->
                paquete = new PaqueteIteracion();

            case RESPUESTA_ITERACION ->
                paquete = new PaqueteRespuestaIteracion();

            case LATENCIA ->
                paquete = new PaqueteLatencia();

            case ACTUALIZACION_TAM_GRUPO ->
                paquete = new PaqueteActualizacionTamGrupo();

            default ->
                throw new IllegalArgumentException(
                    "Tipo de paquete no reconocido");
        }

        // Comprobar que tenemos el paquete completo
        if (datos.length != paquete.getTamPaquete()) {
            throw new IllegalArgumentException(
                "Tamaño de paquete incorrecto");
        }

        // Recuperar los campos del paquete
        paquete.LeerDe(buffer);

        return paquete;
        }    
}
