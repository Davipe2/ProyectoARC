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

### Cliente

Situarse en el directorio `ProyectoARC_cliente` y ejecutar:

**Compilar:**

```bash
mkdir -p build/classes
javac -d build/classes -sourcepath src src/proyectoarc_cliente/ProyectoARC_cliente.java
```

**Ejecutar:**

```bash
java -cp build/classes proyectoarc_cliente.ProyectoARC_cliente
```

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

### Configuracion del cliente

Al iniciar el cliente, se solicitan los siguientes parametros:

| Parametro | Descripcion |
|---|---|
| IP del servidor | Direccion IP del servidor al que se conectaran los clientes. |
| IP loopback | Direccion IP de origen opcional. Solo se solicita cuando la IP del servidor es una direccion loopback. Se puede omitir pulsando ENTER. |
| Numero de clientes | Cantidad de clientes que se crearan desde el ManagerCliente. |
| Numero de iteraciones | Numero de iteraciones que realizara cada cliente. El valor `-1` indica ejecucion infinita. |
| Iniciar simulacion al conectar | Indica si la simulacion debe comenzar automaticamente al registrarse en el servidor. |

Ejemplo de inicio:

```text
Arrancando el ManagerCliente...
Ingrese la IP del servidor: 127.0.0.1
Ingrese IP loopback (opcional, ENTER para omitir): 127.0.0.2
Ingrese el numero de clientes a crear: 250
Ingrese el numero de iteraciones: -1
¿Iniciar simulacion al conectar? (s/n): n
```

### Inicio de la simulacion

Existen dos modos de inicio:

- **Si (`s`):** la simulacion comienza automaticamente al recibir la respuesta al paquete de registro del servidor.
- **No (`n`):** los clientes permanecen esperando hasta recibir un paquete de inicio de simulacion enviado por el servidor.

## Orden de ejecucion

1. Compilar y ejecutar el servidor.
2. Configurar el tamanyo maximo de grupo cuando lo solicite.
3. Ejecutar uno o varios clientes.
4. Introducir los parametros solicitados por el ManagerCliente.
5. Los clientes se registraran en el servidor y seran asignados a sus respectivos grupos.
6. Iniciar la simulacion automaticamente al conectar o esperar a la orden de inicio del servidor, segun la configuracion elegida.

## Notas

- Ambos modulos deben compilarse por separado.
- Si se cambia la configuracion de puertos del servidor, debe actualizarse tambien la configuracion correspondiente del cliente.
- La direccion IP `127.0.0.1` identifica el equipo local. Para conectar equipos diferentes, debe utilizarse la direccion IP correspondiente del servidor.
