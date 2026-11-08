package paquetes;

import java.nio.ByteBuffer;

public class PaqueteIteracion implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + Integer.BYTES + 2 * Float.BYTES; // 13 Bytes
    
    private byte id_paquete;
    public int id_origen;
    public float[] coords;
    
    public PaqueteIteracion() {
        this.id_paquete = (byte) TipoPaquete.ITERACION.getId();
        this.coords = new float[2];
    }

    public PaqueteIteracion(int id_origen, float x, float y) {
        this();
        this.id_origen = id_origen;
        this.coords[0] = x;
        this.coords[1] = y;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_origen = buffer.getInt();
        this.coords[0] = buffer.getFloat();
        this.coords[1] = buffer.getFloat();
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_origen);
        buffer.putFloat(this.coords[0]);
        buffer.putFloat(this.coords[1]);
    }
}