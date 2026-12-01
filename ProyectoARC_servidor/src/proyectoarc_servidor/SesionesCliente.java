package proyectoarc_servidor;

import paquetes.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.Arrays;

public class SesionesCliente {
    public static final int CAPACIDAD_INICIAL = 1 << 16; // 2^16 = 65536

    private final int tamMaxGrupo;
    private int totalOcupados = 0;
    private int maxIdRegistrado = -1;

    private Socket[] socketsTCP;
    private int[] puertosUDP;
    private float[] coordX;
    private float[] coordY;
    private float[] latencias;
    private int[] ocupadosPorGrupo;

    public SesionesCliente(int tamMaxGrupo) {
        if (tamMaxGrupo <= 0) {
            throw new IllegalArgumentException("tamMaxGrupo debe ser mayor que 0: " + tamMaxGrupo);
        }
        this.tamMaxGrupo = tamMaxGrupo;
        this.socketsTCP = new Socket[CAPACIDAD_INICIAL];
        this.puertosUDP = new int[CAPACIDAD_INICIAL];
        this.coordX = new float[CAPACIDAD_INICIAL];
        this.coordY = new float[CAPACIDAD_INICIAL];
        this.latencias = new float[CAPACIDAD_INICIAL];

        int numGruposIniciales = Math.max(1, (CAPACIDAD_INICIAL + tamMaxGrupo - 1) / tamMaxGrupo);
        this.ocupadosPorGrupo = new int[numGruposIniciales];
    }

    private void asegurarCapacidadId(int id) {
        if (id < 0) {
            throw new IllegalArgumentException("El id no puede ser negativo: " + id);
        }
        if (id >= socketsTCP.length) {
            int nuevaCapacidad = socketsTCP.length;
            while (nuevaCapacidad <= id) {
                nuevaCapacidad <<= 1; // Duplica capacidad
            }
            this.socketsTCP = Arrays.copyOf(this.socketsTCP, nuevaCapacidad);
            this.puertosUDP = Arrays.copyOf(this.puertosUDP, nuevaCapacidad);
            this.coordX = Arrays.copyOf(this.coordX, nuevaCapacidad);
            this.coordY = Arrays.copyOf(this.coordY, nuevaCapacidad);
            this.latencias = Arrays.copyOf(this.latencias, nuevaCapacidad);
        }

        int grupo = id / tamMaxGrupo;
        if (grupo >= ocupadosPorGrupo.length) {
            int nuevaCapacidadGrupos = ocupadosPorGrupo.length;
            while (nuevaCapacidadGrupos <= grupo) {
                nuevaCapacidadGrupos <<= 1; // Duplica capacidad de grupos
            }
            this.ocupadosPorGrupo = Arrays.copyOf(this.ocupadosPorGrupo, nuevaCapacidadGrupos);
        }
    }

    public void registrarOActualizar(int id, Socket socketTCP, int puertoUDP, float x, float y, float latencia) {
        asegurarCapacidadId(id);
        int grupo = id / tamMaxGrupo;
        boolean estabaLibre = (socketsTCP[id] == null);
        if (estabaLibre && socketTCP != null) {
            ocupadosPorGrupo[grupo]++;
            totalOcupados++;
        } else if (!estabaLibre && socketTCP == null) {
            ocupadosPorGrupo[grupo]--;
            totalOcupados--;
        }
        if (socketTCP != null && id > maxIdRegistrado) {
            maxIdRegistrado = id;
        }
        socketsTCP[id] = socketTCP;
        puertosUDP[id] = puertoUDP;
        coordX[id] = x;
        coordY[id] = y;
        latencias[id] = latencia;
    }

    public void actualizarCoords(int id, float x, float y) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            coordX[id] = x;
            coordY[id] = y;
        }
    }

    public void actualizarLatencia(int id, float latencia) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            latencias[id] = latencia;
        }
    }

    public void liberar(int id) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            socketsTCP[id] = null;
            puertosUDP[id] = 0;
            coordX[id] = 0.0f;
            coordY[id] = 0.0f;
            latencias[id] = 0.0f;
            int grupo = id / tamMaxGrupo;
            ocupadosPorGrupo[grupo]--;
            totalOcupados--;
        }
    }

    public int obtenerTamGrupo(int grupo) {
        if (grupo < 0 || grupo >= ocupadosPorGrupo.length) {
            return 0;
        }
        return ocupadosPorGrupo[grupo];
    }

    public int grupoDeId(int id) {
        return id / tamMaxGrupo;
    }

    public int capacidadActual() {
        return socketsTCP.length;
    }

    public boolean estaOcupado(int id) {
        return id >= 0 && id < socketsTCP.length && socketsTCP[id] != null;
    }

    // Referencias directas para iterar fuera del bucle en pantallas o cálculos
    public Socket[] referenciaSocketsTCP() {
        return socketsTCP;
    }

    public float[] referenciaCoordX() {
        return coordX;
    }

    public float[] referenciaCoordY() {
        return coordY;
    }

    public float[] referenciaLatencias() {
        return latencias;
    }

    public InputStream getStreamEntrada(int id) throws IOException {
        return socketsTCP[id].getInputStream();
    }

    public void enviarPaqueteTCP(int id, Paquete paquete, ByteBuffer bufferAux) throws IOException {
        Socket socketTCP = socketsTCP[id];
        if (socketTCP == null) {
            return;
        }
        bufferAux.clear();
        paquete.escribirEn(bufferAux);
        bufferAux.flip();

        OutputStream out = socketTCP.getOutputStream();
        out.write(bufferAux.array(), 0, bufferAux.limit());
        out.flush();
    }

    public void enviarPaqueteUDP(int id, Paquete paquete, ByteBuffer bufferSalida, DatagramSocket socketUDP) throws IOException {
        Socket socketTCP = socketsTCP[id];
        if (socketTCP == null) {
            return;
        }
        bufferSalida.clear();
        paquete.escribirEn(bufferSalida);
        bufferSalida.flip();

        DatagramPacket datagrama = new DatagramPacket(
            bufferSalida.array(),
            bufferSalida.limit(),
            socketTCP.getInetAddress(),
            puertosUDP[id]
        );

        socketUDP.send(datagrama);
    }

    public int totalOcupados() {
        return totalOcupados;
    }

    public int maxIdRegistrado() {
        return maxIdRegistrado;
    }

    public int numGruposActivos() {
        if (maxIdRegistrado < 0) return 0;
        return (maxIdRegistrado / tamMaxGrupo) + 1;
    }

    // Siguiente id libre a partir de un id inicial (por ejemplo idGrupo * tamMaxGrupo)
    public int siguienteIdLibreDesde(int desdeId) {
        int inicio = Math.max(0, desdeId);
        int limite = socketsTCP.length;
        for (int i = inicio; i < limite; i++) {
            if (socketsTCP[i] == null) {
                return i;
            }
        }
        return limite; // Si todos están ocupados, devolverá >= capacidad y forzará redimensionado
    }

    public Socket socketTCPDe(int id) {
        if (id < 0 || id >= socketsTCP.length) {
            return null;
        }
        return socketsTCP[id];
    }
}