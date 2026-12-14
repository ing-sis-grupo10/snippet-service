# snippet-service

Servicio principal de Snippet Searcher y el único público (detrás de nginx, bajo `/api`). Coordina cada
operación sobre los snippets y guarda sus datos, su estado y sus tests. Lo demás se lo pide a otros servicios:

| Servicio | Para qué |
|---|---|
| Auth0 | Identificar al usuario: cada pedido trae un JWT y el usuario es su `sub` |
| permission-service | Saber qué rol tiene el usuario sobre un snippet (`OWNER` o `READ`) y buscar usuarios |
| asset-service | Guardar el código de los snippets |
| Servicios de lenguaje (hoy, printscript-service) | Validar, lintear, formatear y testear el código |
| Redis | La cola por la que se les piden los trabajos en segundo plano |

Los endpoints están en `snippet-searcher-infra/docs/contracts.md`.

## Requisitos

- Java 21
- Docker, para levantar la base y los demás servicios con el `docker-compose.dev.yml` de
  [snippet-searcher-infra](https://github.com/ing-sis-grupo10/snippet-searcher-infra)

## Uso

```sh
./gradlew build     # compila, corre los chequeos e instala el hook de pre-commit
./gradlew check     # tests + Spotless + Checkstyle + SpotBugs + cobertura (mínimo 80%)
```

Los tests usan una base H2 en memoria y simulan los demás servicios. Solo dos necesitan Docker: `MigrationsTest`,
que prueba las migraciones contra un PostgreSQL real, y `BackgroundJobsTest`, que prueba la cola contra un Redis
real. Si Docker está apagado se saltean, y en el CI corren siempre.

## Configuración

| Variable | Qué es | Por defecto |
|---|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Base PostgreSQL | — |
| `AUTH0_DOMAIN` | Dominio de Auth0 que emite los tokens | — |
| `AUTH0_AUDIENCE` | Identificador de la API en Auth0 | — |
| `PERMISSION_SERVICE_URL` | URL de permission-service | `http://localhost:8081` |
| `PRINTSCRIPT_SERVICE_URL` | URL de printscript-service | `http://localhost:8083` |
| `ASSET_SERVICE_URL` | URL de asset-service | `http://localhost:8084/v1/asset` |
| `SPRING_DATA_REDIS_HOST`, `SPRING_DATA_REDIS_PORT` | Redis, para los trabajos en segundo plano | `localhost`, `6379` |
| `CORS_ALLOWED_ORIGINS` | Páginas de **otro** dominio que pueden usar la API, separadas por coma. La UI en el mismo dominio no la necesita | `http://localhost:5173` |

### Operaciones que tocan varios servicios

Crear, editar y borrar siguen siempre el mismo orden: **preguntar** (permisos y validación), **preparar** (lo
que va en otros servicios) y **confirmar** (una transacción corta en la base, que decide todo de una vez). Si
algo se corta antes de confirmar, no pasó nada. El porqué está en el `report.md` de snippet-searcher-infra.

Nunca se llama a otro servicio con una transacción abierta: lo controla
`noDatabaseConnectionIsHeldWhileCallingOtherServices`.

### Trabajos en segundo plano

Cambiar una regla obliga a reprocesar todos los snippets del usuario en ese lenguaje (#12 y #15), y editar un
snippet, a correr todos sus tests (#16). Puede tardar, así que el pedido solo guarda y responde; el resto pasa
después, en el paquete `jobs`:

1. **Marcar.** En la misma transacción se guarda el cambio y lo que hay que rehacer pasa a `PENDING`, con una
   revisión más.
2. **Enviar.** `JobDispatcher` busca una vez por segundo lo que falta enviar y lo publica en
   `<operación>-requests.<lenguaje>` (`lint`, `format` o `test`).
3. **Guardar.** `MessageConsumer` lee `<operación>-results`, guarda el resultado y recién ahí confirma.

La lista de lo que falta es la base, no Redis. Así, pase lo que pase, se sigue desde donde quedó:

| Si pasa esto | Qué ocurre |
|---|---|
| Redis está caído | El cambio se guarda igual. Los trabajos quedan `PENDING` y se envían cuando vuelve |
| El servicio se reinicia a la mitad | Al arrancar envía lo que faltaba y lee los resultados que llegaron mientras tanto |
| El usuario cambia las reglas otra vez | Sube la revisión: los resultados de la anterior se descartan |
| Un resultado llega dos veces | El segundo se descarta: el trabajo ya no está `PENDING` |
| Falta el archivo de un snippet, o el lenguaje no puede procesarlo | Ese queda `FAILED` y los demás siguen |
| Un mensaje se pierde | A los 10 minutos sin respuesta se envía de nuevo |

Al crear o editar un snippet, el linteo se hace en el momento, porque es uno solo y el usuario está esperando; el
formateo va por la cola. El código formateado se guarda en un archivo aparte: el del usuario nunca se modifica.

**Versión nueva de un lenguaje (#17).** Cada servicio de lenguaje avisa su versión al arrancar, por el stream
`language-versions`. `LanguageVersions` la compara con la última guardada y, si cambió, deja `PENDING` el lint de
todos los snippets de ese lenguaje. Antes espera 2 minutos sin avisos nuevos: durante un deploy conviven réplicas
viejas y nuevas, y las viejas responderían con el motor anterior. Un reinicio con la misma versión no hace nada.

Para sumar una operación se agrega una clase que implemente `BackgroundOperation`.

### Cambiar las tablas

Las tablas las crea [Flyway](https://documentation.red-gate.com/fd) al arrancar, con los archivos de
`src/main/resources/db/migration`. Para cambiarlas se agrega un archivo nuevo (`V2__lo_que_cambia.sql`, `V3__...`).
**Nunca se modifica uno que ya está en `dev`**: las bases donde ya corrió no lo vuelven a ejecutar, y Flyway no
deja arrancar el servicio si detecta que cambió.

### Agregar un lenguaje

El código no conoce ningún lenguaje en particular: a todos les habla igual, con el contrato de `contracts.md`.
Para agregar uno alcanza con desplegar su servicio y configurar su URL, en `application.yaml`
(`languages.<lenguaje>.url`) o con la variable de entorno `LANGUAGES_<LENGUAJE>_URL`.

## Calidad

| Herramienta | Qué hace |
|---|---|
| Spotless | Formato (Google Java Format, estilo AOSP) |
| Checkstyle | Convenciones de nombres, imports y estilo |
| SpotBugs | Bugs comunes por análisis estático |
| JaCoCo | Cobertura mínima del 80% |
| Hook de pre-commit | Antes de cada commit corre `spotlessCheck`, Checkstyle y los tests. Se instala con `./gradlew build` |

## CI/CD

| Workflow | Cuándo | Qué hace |
|---|---|---|
| `ci.yml` | En cada pull request | `./gradlew check` |
| `dev_ci_cd.yml` | Push a `dev` | Build, publica `ghcr.io/ing-sis-grupo10/snippet-service:dev` y actualiza el servicio en la VM de dev |
| `prod_ci_cd.yml` | Push a `prod` | Lo mismo con el tag `:prod` en la VM de prod |
