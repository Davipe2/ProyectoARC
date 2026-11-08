package paquetes;

import java.nio.ByteBuffer;

public class PaqueteInicioSimulacion implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + Integer.BYTES; // 5 bytes
    
    private byte id_paquete;
    public int tam_grupo;

    public PaqueteInicioSimulacion() {
        this.id_paquete = (byte) TipoPaquete.INICIO_SIMULACION.getId();
    }

    public PaqueteInicioSimulacion(int tam_grupo) {
        this();
        this.tam_grupo = tam_grupo;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.tam_grupo = buffer.getInt();
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.tam_grupo);
    }
}