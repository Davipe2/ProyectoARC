package paquetes;

import java.nio.ByteBuffer;

public class PaqueteLatencia implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + Integer.BYTES + Float.BYTES; // 9 bytes

    private byte id_paquete;
    public int id_origen;
    public float latencia;

    public PaqueteLatencia() {
        this.id_paquete = (byte) TipoPaquete.LATENCIA.getId();
    }

    public PaqueteLatencia(int id_origen, float latencia) {
        this();
        this.id_origen = id_origen;
        this.latencia = latencia;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_origen = buffer.getInt();
        this.latencia = buffer.getFloat();
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_origen);
        buffer.putFloat(this.latencia);
    }
}