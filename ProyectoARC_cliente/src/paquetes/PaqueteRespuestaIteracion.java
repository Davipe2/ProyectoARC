package paquetes;

import java.nio.ByteBuffer;

public class PaqueteRespuestaIteracion implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + Integer.BYTES; // 5 bytes

    private byte id_paquete;
    public int id_destino;

    public PaqueteRespuestaIteracion() {
        this.id_paquete = (byte) TipoPaquete.RESPUESTA_ITERACION.getId();
    }

    public PaqueteRespuestaIteracion(int id_destino) {
        this();
        this.id_destino = id_destino;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_destino = buffer.getInt();
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_destino);
    }
}