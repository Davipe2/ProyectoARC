package paquetes;

import java.nio.ByteBuffer;

public class PaqueteLatencia implements Paquete {

    public static final int TAM_PAQUETE = Byte.BYTES + Integer.BYTES + Float.BYTES + Byte.BYTES; // 10 bytes

    private byte id_paquete;
    public int id_origen;
    public float latencia;
    public boolean finSimulacion;

    public PaqueteLatencia() {
        this.id_paquete = (byte) TipoPaquete.LATENCIA.getId();
    }

    public PaqueteLatencia(int id_origen, float latencia) {
        this(id_origen, latencia, false);
    }

    public PaqueteLatencia(int id_origen, float latencia, boolean finSimulacion) {
        this();
        this.id_origen = id_origen;
        this.latencia = latencia;
        this.finSimulacion = finSimulacion;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_origen = buffer.getInt();
        this.latencia = buffer.getFloat();
        this.finSimulacion = buffer.get() != 0;
    }

    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_origen);
        buffer.putFloat(this.latencia);
        buffer.put((byte) (this.finSimulacion ? 1 : 0));
    }
}