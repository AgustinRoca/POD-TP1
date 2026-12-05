# Trabajo Práctico 1: Elecciones (Java RMI)

Sistema distribuido de votación hecho con Java RMI para la materia Programación de Objetos Distribuidos (POD) del ITBA,
grupo 5, 2022. Un servidor guarda el estado de los comicios y cuatro clientes de línea de comandos permiten abrirlos y
cerrarlos, registrar fiscales que reciben un aviso por cada voto a su partido en su mesa, emitir votos desde un CSV y
consultar resultados. Mientras los comicios están abiertos las consultas devuelven un conteo parcial FPTP; al cerrarlos,
el resultado final es FPTP por mesa, SPAV por provincia y STAR a nivel nacional.

El informe del trabajo está en [`informe.pdf`](informe.pdf).

Estado: trabajo práctico terminado, no se mantiene. En 2026 se corrigieron varios errores: los porcentajes salían 100
veces más chicos, una provincia sin votos rompía la consulta final y trababa las siguientes, un voto que llegaba justo
al cerrar los comicios podía perderse aunque el cliente lo contara, SPAV contaba como aprobados a los partidos con
puntaje 0, y no se verificaban las opciones obligatorias ni se terminaba con código de error cuando algo fallaba.

## Requisitos

- JDK 8 (el código compila con `source`/`target` 1.8; CI solo prueba con JDK 8, y el plugin JaCoCo 0.7.1 es anterior
  a Java 9)
- Maven 3

## Compilación

Desde la raíz del repositorio:

```bash
mvn clean package
```

Esto corre los tests y genera dos paquetes:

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
./run-vote -DserverAddress=xx.xx.xx.xx:1099 -DvotesPath=../../src/main/resources/votos.csv
```

El ejemplo usa los votos de prueba del repositorio,
[`client/src/main/resources/votos.csv`](client/src/main/resources/votos.csv). Cada línea del CSV (separado por `;`,
sin encabezado) tiene mesa, provincia, partidos puntuados (`PARTIDO|puntaje` separados por coma) y el partido elegido
para FPTP. Las líneas vacías se ignoran. Partidos válidos: BUFFALO, JACKALOPE, LEOPARD, LYNX, OWL, TIGER, TURTLE.
Provincias: JUNGLE, SAVANNAH, TUNDRA.

Al terminar imprime cuántos votos se registraron. Si alguno no se pudo registrar (por ejemplo, porque los comicios no
estaban abiertos) termina con código de error.

### Consulta

```bash
./run-query -DserverAddress=xx.xx.xx.xx:1099 [ -Dstate=provincia | -Did=numeroDeMesa ] -DoutPath=salida.csv
```

Sin `-Dstate` ni `-Did` devuelve el resultado nacional. Pasar los dos a la vez es un error. El resultado se escribe en
`-DoutPath` como CSV separado por `;`, con cada campo entre comillas.

## Pruebas

`mvn package` corre los tests. Después, `e2e/run.sh` (en Linux, con Python 3) levanta el servidor, corre los cuatro
clientes con `votos.csv` como se describe arriba y compara cada consulta con lo que calcula
[`e2e/expected.py`](e2e/expected.py) a partir del mismo CSV. CI corre las dos cosas en cada push.

## Estructura

- `api/`: interfaces remotas, modelos, excepciones y utilidades compartidas
- `server/`: implementación de los servicios, sistemas de votación y tests
- `client/`: los cuatro clientes y sus scripts (`src/main/assembly/overlay/`)
- `e2e/`: prueba de punta a punta del servidor y los clientes
- `informe.pdf`: informe del trabajo

## Licencia

[MIT](LICENSE)
