package paquetes;

import java.nio.ByteBuffer;

public class PaqueteRespuestaAcceso implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + (4 * Integer.BYTES) + Byte.BYTES; // 18 bytes

    private byte id_paquete;
    public int id_asignada;
    public int id_grupo;
    public int tam_grupo;
    public int puerto_udp_servidor;
    public boolean iniciarSimulacion;

    public PaqueteRespuestaAcceso() {
        this.id_paquete = (byte) TipoPaquete.RESPUESTA_ACCESO.getId();
    }

    public PaqueteRespuestaAcceso(int id_asignada, int id_grupo, int tam_grupo, int puerto_udp_servidor, boolean iniciarSimulacion) {
        this();
        this.id_asignada = id_asignada;
        this.id_grupo = id_grupo;
        this.tam_grupo = tam_grupo;
        this.puerto_udp_servidor = puerto_udp_servidor;
        this.iniciarSimulacion = iniciarSimulacion;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_asignada = buffer.getInt();
        this.id_grupo = buffer.getInt();
        this.tam_grupo = buffer.getInt();
        this.puerto_udp_servidor = buffer.getInt();
        this.iniciarSimulacion = buffer.get() == (byte) 1;
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_asignada);
        buffer.putInt(this.id_grupo);
        buffer.putInt(this.tam_grupo);
        buffer.putInt(this.puerto_udp_servidor);
        buffer.put((byte) (this.iniciarSimulacion ? 1 : 0));
    }
}