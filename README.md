# Trabajo Práctico 1: Elecciones (Java RMI)

Sistema distribuido de votación hecho con Java RMI para la materia Programación de Objetos Distribuidos (POD) del ITBA,
grupo 5, 2022. Un servidor guarda el estado de los comicios y cuatro clientes de línea de comandos permiten abrirlos y
cerrarlos, registrar fiscales que reciben un aviso por cada voto en su mesa, emitir votos desde un CSV y consultar
resultados. Mientras los comicios están abiertos las consultas devuelven un conteo parcial FPTP; al cerrarlos, el
resultado final es FPTP por mesa, SPAV por provincia y STAR a nivel nacional.

El enunciado y las decisiones de diseño están en [`informe.pdf`](informe.pdf).

Estado: trabajo práctico terminado, no se mantiene.

## Requisitos

- JDK 8 o posterior (el código compila con `source`/`target` 1.8)
- Maven 3

## Compilación

Desde la raíz del repositorio:

```bash
mvn clean package
```

Esto corre los tests del servidor y genera dos paquetes:

- `server/target/elecciones-server-1.0-SNAPSHOT-bin.tar.gz`
- `client/target/elecciones-client-1.0-SNAPSHOT-bin.tar.gz`

## Servidor

```bash
cd server/target
tar -xzf elecciones-server-1.0-SNAPSHOT-bin.tar.gz
cd elecciones-server-1.0-SNAPSHOT
./run-server.sh
```

El servidor crea su propio registry RMI en el puerto 1099, así que no hace falta correr `run-registry.sh` (si se corre
antes, el puerto queda ocupado y el servidor no arranca).

## Clientes

```bash
cd client/target
tar -xzf elecciones-client-1.0-SNAPSHOT-bin.tar.gz
cd elecciones-client-1.0-SNAPSHOT
```

Todos los clientes reciben `-DserverAddress=xx.xx.xx.xx:1099` con la IP y el puerto del servidor.

### Administración

```bash
./run-management -DserverAddress=xx.xx.xx.xx:1099 -Daction=open|state|close
```

- `open`: abre los comicios
- `state`: consulta el estado de los comicios
- `close`: cierra los comicios

### Fiscalización

```bash
./run-fiscal -DserverAddress=xx.xx.xx.xx:1099 -Did=numeroDeMesa -Dparty=partido
```

Registra un fiscal del partido en la mesa. Solo se puede hacer antes de abrir los comicios. El cliente queda
escuchando e imprime una línea por cada voto a ese partido en esa mesa.

### Votación

```bash
./run-vote -DserverAddress=xx.xx.xx.xx:1099 -DvotesPath=votos.csv
```

Cada línea del CSV (separado por `;`) tiene mesa, provincia, partidos puntuados (`PARTIDO|puntaje` separados por coma)
y el partido elegido para FPTP. Hay un ejemplo en [`client/src/main/resources/votos.csv`](client/src/main/resources/votos.csv).
Partidos válidos: BUFFALO, JACKALOPE, LEOPARD, LYNX, OWL, TIGER, TURTLE. Provincias: JUNGLE, SAVANNAH, TUNDRA.

### Consulta

```bash
./run-query -DserverAddress=xx.xx.xx.xx:1099 [ -Dstate=provincia | -Did=numeroDeMesa ] -DoutPath=salida.csv
```

Sin `-Dstate` ni `-Did` devuelve el resultado nacional. Pasar los dos a la vez es un error.

## Estructura

- `api/`: interfaces remotas, modelos, excepciones y utilidades compartidas
- `server/`: implementación de los servicios, sistemas de votación y tests
- `client/`: los cuatro clientes y sus scripts (`src/main/assembly/overlay/`)
- `informe.pdf`: informe del trabajo

## Licencia

[MIT](LICENSE)
