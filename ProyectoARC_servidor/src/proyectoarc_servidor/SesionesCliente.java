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
    public static final int TAM_BUFFER_CLIENTE = 16;

    private final int tamMaxGrupo;
    private int totalOcupados = 0;
    private int maxIdRegistrado = -1;

    private Socket[] socketsTCP;
    private int[] puertosUDP;
    private float[] coordX;
    private float[] coordY;
    private float[] latencias;
    private int[] ocupadosPorGrupo;
    private boolean[] finSimulacion;
    private ByteBuffer[] buffersTCP;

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
        this.finSimulacion = new boolean[CAPACIDAD_INICIAL];

        int numGruposIniciales = Math.max(1, (CAPACIDAD_INICIAL + tamMaxGrupo - 1) / tamMaxGrupo);
        this.ocupadosPorGrupo = new int[numGruposIniciales];
        this.buffersTCP = new ByteBuffer[CAPACIDAD_INICIAL];
        for (int i = 0; i < CAPACIDAD_INICIAL; i++) {
            this.buffersTCP[i] = ByteBuffer.allocate(TAM_BUFFER_CLIENTE);
        }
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
            this.finSimulacion = Arrays.copyOf(this.finSimulacion, nuevaCapacidad);
            int anteriorCapacidad = this.buffersTCP.length;
            this.buffersTCP = Arrays.copyOf(this.buffersTCP, nuevaCapacidad);
            for (int i = anteriorCapacidad; i < nuevaCapacidad; i++) {
                this.buffersTCP[i] = ByteBuffer.allocate(TAM_BUFFER_CLIENTE);
            }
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

    public synchronized void registrar(int id, Socket socketTCP, int puertoUDP, float x, float y, float latencia) {
        asegurarCapacidadId(id);
        int grupo = id / tamMaxGrupo;

        ocupadosPorGrupo[grupo]++;
        totalOcupados++;

        if (id > maxIdRegistrado) {
            maxIdRegistrado = id;
        }
        socketsTCP[id] = socketTCP;
        puertosUDP[id] = puertoUDP;
        coordX[id] = x;
        coordY[id] = y;
        latencias[id] = latencia;
        this.finSimulacion[id] = false;
        //Actualizar grupo
    }

    public void setCoords(int id, float x, float y) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            coordX[id] = x;
            coordY[id] = y;
        }
    }

    public void setLatencia(int id, float latencia) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            latencias[id] = latencia;
        }
    }

    public synchronized void liberar(int id) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            socketsTCP[id] = null;
            puertosUDP[id] = 0;
            coordX[id] = 0.0f;
            coordY[id] = 0.0f;
            latencias[id] = 0.0f;
            this.finSimulacion[id] = false;
            int grupo = id / tamMaxGrupo;
            ocupadosPorGrupo[grupo]--;
            totalOcupados--;
            if (this.buffersTCP[id] != null) {
                this.buffersTCP[id].clear();
            }
        }
    }
    public ByteBuffer getBufferTCP(int id) {
        if (id < 0 || id >= buffersTCP.length) {
            return null;
        }
        return buffersTCP[id];
    }

    public void setFinSimulacion(int id, boolean finSimulacion) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            this.finSimulacion[id] = finSimulacion;
        }
    }

    public boolean getFinSimulacion(int id) {
        if (id >= 0 && id < socketsTCP.length && socketsTCP[id] != null) {
            return this.finSimulacion[id];
        }
        return false;
    }

    public synchronized int getTamGrupo(int grupo) {
        if (grupo < 0 || grupo >= ocupadosPorGrupo.length) {
            return 0;
        }
        return ocupadosPorGrupo[grupo];
    }

    public int getGrupo(int id) {
        return id / tamMaxGrupo;
    }

    public int getCapacidadActual() {
        return socketsTCP.length;
    }

    // Referencias directas para iterar fuera del bucle en pantallas o cálculos
    public Socket[] getSocketsTCP() {
        return socketsTCP;
    }

    public float[] getCoordX() {
        return coordX;
    }

    public float[] getCoordY() {
        return coordY;
    }

    public float[] getLatencias() {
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

    public void enviarPaqueteUDP(int id, Paquete paquete, ByteBuffer bufferSalida,
                             DatagramPacket datagrama, DatagramSocket socketUDP) throws IOException {
        if (id < 0 || id >= socketsTCP.length) {
            return;
        }
        Socket socketTCP = socketsTCP[id];
        if (socketTCP == null) {
            return;
        }
        bufferSalida.clear();
        paquete.escribirEn(bufferSalida);
        bufferSalida.flip();

        datagrama.setLength(bufferSalida.limit());
        datagrama.setAddress(socketTCP.getInetAddress());
        datagrama.setPort(puertosUDP[id]);
        socketUDP.send(datagrama);
}

    public synchronized int getTotalOcupados() {
        return totalOcupados;
    }

    public int getMaxIdRegistrado() {
        return maxIdRegistrado;
    }

    public int getNumGruposActivos() {
        for (int id = socketsTCP.length - 1; id >= 0; id--) {
            if (socketsTCP[id] != null) {
                return (id / tamMaxGrupo) + 1;
            }
        }
        return 0;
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

    public Socket getSocketTCP(int id) {
        if (id < 0 || id >= socketsTCP.length) {
            return null;
        }
        return socketsTCP[id];
    }
}