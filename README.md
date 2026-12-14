# snippet-service

Servicio principal de Snippet Searcher y el único público (detrás de nginx, bajo `/api`). Coordina cada
operación sobre los snippets y guarda sus datos, su estado y sus tests. Lo demás se lo pide a otros servicios:

| Servicio | Para qué |
|---|---|
| Auth0 | Identificar al usuario: cada pedido trae un JWT y el usuario es su `sub` |
| permission-service | Saber qué rol tiene el usuario sobre un snippet (`OWNER` o `READ`) y buscar usuarios |
| asset-service | Guardar el código de los snippets |
| Servicios de lenguaje (hoy, printscript-service) | Validar, lintear, formatear y testear el código |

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

Los tests usan una base H2 en memoria y simulan los demás servicios. El único que necesita Docker es
`MigrationsTest`, que prueba las migraciones contra un PostgreSQL real: si Docker está apagado se saltea, y en el
CI corre siempre.

## Configuración

| Variable | Qué es | Por defecto |
|---|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Base PostgreSQL | — |
| `AUTH0_DOMAIN` | Dominio de Auth0 que emite los tokens | — |
| `AUTH0_AUDIENCE` | Identificador de la API en Auth0 | — |
| `PERMISSION_SERVICE_URL` | URL de permission-service | `http://localhost:8081` |
| `PRINTSCRIPT_SERVICE_URL` | URL de printscript-service | `http://localhost:8083` |
| `ASSET_SERVICE_URL` | URL de asset-service | `http://localhost:8084/v1/asset` |
| `CORS_ALLOWED_ORIGINS` | Páginas de **otro** dominio que pueden usar la API, separadas por coma. La UI en el mismo dominio no la necesita | `http://localhost:5173` |

### Operaciones que tocan varios servicios

Crear, editar y borrar siguen siempre el mismo orden: **preguntar** (permisos y validación), **preparar** (lo
que va en otros servicios) y **confirmar** (una transacción corta en la base, que decide todo de una vez). Si
algo se corta antes de confirmar, no pasó nada. El porqué está en el `report.md` de snippet-searcher-infra.

Nunca se llama a otro servicio con una transacción abierta: lo controla
`noDatabaseConnectionIsHeldWhileCallingOtherServices`.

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
