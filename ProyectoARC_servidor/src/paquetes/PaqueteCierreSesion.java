package paquetes;

import java.nio.ByteBuffer;

public class PaqueteCierreSesion implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + Integer.BYTES; // 5 bytes
    
    private byte id_paquete;
    public int id_cierre;

    public PaqueteCierreSesion() {
        this.id_paquete = (byte) TipoPaquete.CIERRE_SESION.getId();
    }

    public PaqueteCierreSesion(int id_cierre) {
        this();
        this.id_cierre = id_cierre;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_cierre = buffer.getInt();
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_cierre);
    }
}