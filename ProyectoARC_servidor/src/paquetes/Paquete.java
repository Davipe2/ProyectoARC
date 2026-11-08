package paquetes;

import java.nio.ByteBuffer;

public interface Paquete {
    public int getTamPaquete();
    public void LeerDe(ByteBuffer buffer);
    public void escribirEn(ByteBuffer buffer);
}