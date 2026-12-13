# ProyectoARC

Aplicacion cliente-servidor para la ejecucion de simulaciones distribuidas mediante TCP y UDP.

## Requisitos

- Java JDK instalado (incluye `javac` y `java`).
- Los puertos TCP y UDP utilizados por el servidor deben estar disponibles.

## Estructura del proyecto

El proyecto esta dividido en dos modulos independientes:

```text
ProyectoARC/
├── ProyectoARC_cliente/
│   ├── src/
│   │   ├── paquetes/
│   │   └── proyectoarc_cliente/
│   └── build/
│
└── ProyectoARC_servidor/
    ├── src/
    │   ├── paquetes/
    │   └── proyectoarc_servidor/
    └── build/
```

## Compilacion y ejecucion

No es necesario utilizar un IDE ni Apache Ant. Se puede compilar y ejecutar directamente desde la terminal utilizando `javac` y `java`.

### Servidor

Situarse en el directorio `ProyectoARC_servidor` y ejecutar:

**Compilar:**

```bash
mkdir -p build/classes
javac -d build/classes -sourcepath src src/proyectoarc_servidor/ProyectoARC_servidor.java
```

**Ejecutar:**

```bash
java -cp build/classes proyectoarc_servidor.ProyectoARC_servidor
```

El servidor debe iniciarse antes de conectar los clientes.

> Si se modifica el codigo fuente, basta con volver a ejecutar el comando de compilacion (`javac`) antes de iniciar la aplicacion.

### Compatibilidad entre sistemas operativos

Los comandos anteriores utilizan sintaxis compatible con terminales Linux y macOS.

En PowerShell, el comando para crear el directorio de compilacion es:

```powershell
New-Item -ItemType Directory -Force build\classes
```

Los comandos `javac` y `java` funcionan de la misma manera en ambos entornos. Unicamente cambia el separador de las rutas (`/` o `\`).

## Parametros de configuracion

### Tamanyo maximo del grupo

El tamanyo maximo del grupo determina cuantos clientes pueden pertenecer a un mismo grupo de simulacion.

- Debe ser un entero positivo.
- Los clientes se asignan a grupos en funcion de su identificador.

Por ejemplo, con un tamanyo de grupo de `8`:

| Identificadores | Grupo |
|---|---|
| 0 – 7 | 0 |
| 8 – 15 | 1 |
| 16 – 23 | 2 |
| 24 – 31 | 3 |

### Puertos de comunicacion

Configuracion actual del servidor:

| Protocolo | Puerto |
|---|---|
| TCP | 5000 |
| UDP | 7001 – 7008 |

El servidor utiliza 8 sockets UDP, distribuidos entre esos puertos.

Los puertos deben estar disponibles y no estar bloqueados por el firewall.

## Orden de ejecucion

1. Compilar y ejecutar el servidor.
2. Configurar el tamanyo maximo de grupo cuando lo solicite.
3. Ejecutar uno o varios clientes.
4. Los clientes se registraran en el servidor y seran asignados a sus respectivos grupos.
5. Iniciar la simulacion desde la interfaz de la aplicacion, segun la configuracion utilizada.

## Notas

- Ambos modulos deben compilarse por separado.
- Si se cambia la configuracion de puertos del servidor, debe actualizarse tambien la configuracion correspondiente del cliente.