package paquetes;

public class PaqueteSolicitudAcceso implements Paquete {
    
    public static final int TAM_PAQUETE = Byte.BYTES + (2 * Integer.BYTES); // 9 bytes

    private byte id_paquete;
    public int num_grupo;
    public int puerto_udp_cliente;

    public PaqueteSolicitudAcceso() {
        this.id_paquete = (byte) 1;
    }

    public PaqueteSolicitudAcceso(int num_grupo, int puerto_udp_cliente) {
        this();
        this.num_grupo = num_grupo;
        this.puerto_udp_cliente = puerto_udp_cliente;
    }

    @Override
    public int getTamPaquete() {
        return TAM_PAQUETE;
    }

    @Override
    public void LeerDe(ByteBuffer buffer) {
        this.num_grupo = buffer.getInt();
        this.puerto_udp_cliente = buffer.getInt();
    }
    
    @Override
    public void escribirEn(ByteBuffer buffer) {
        buffer.put(this.id_paquete);
        buffer.putInt(this.num_grupo);
        buffer.putInt(this.puerto_udp_cliente);
    }
}