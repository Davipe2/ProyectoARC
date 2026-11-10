package paquetes;

import java.nio.ByteBuffer;

public class PaqueteSolicitudAcceso implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + (2 * Integer.BYTES)  + Byte.BYTES; // 10 bytes

    private byte id_paquete;
    public int id_grupo;
    public int puerto_udp_cliente;
    public boolean iniciar_al_conectar;

    public PaqueteSolicitudAcceso() {
        this.id_paquete = (byte) TipoPaquete.SOLICITUD_ACCESO.getId();
    }

    public PaqueteSolicitudAcceso(int id_grupo, int puerto_udp_cliente, boolean iniciar_al_conectar) {
        this();
        this.id_grupo = id_grupo;
        this.puerto_udp_cliente = puerto_udp_cliente;
        this.iniciar_al_conectar = iniciar_al_conectar;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.id_grupo = buffer.getInt();
        this.puerto_udp_cliente = buffer.getInt();
        this.iniciar_al_conectar = buffer.get() == (byte) 1;
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.id_grupo);
        buffer.putInt(this.puerto_udp_cliente);
        buffer.put((byte) (this.iniciar_al_conectar ? 1 : 0));
    }
}