
# Backend academico U12

Guia de construccion, ejecucion y comprobacion sin depender de un IDE. Los comandos estan escritos para PowerShell en Windows y deben ejecutarse desde la raiz que contiene `pom.xml`.

## Requisitos

- JDK 21 o JDK 25. El proyecto fija `maven.compiler.release=21`: ambos JDK compilan para Java 21; la imagen de ejecucion Docker usa Java 25.
- Docker Desktop con el motor iniciado y Docker Compose v2.
- PowerShell 5.1 o posterior. `curl.exe` se usa solo en los ejemplos manuales.

Instala Eclipse Temurin JDK 25 (recomendado para coincidir con la imagen Docker) o JDK 21 desde <https://adoptium.net/>. Despues de instalar, configura `JAVA_HOME` para el JDK que quieras usar y agrega `%JAVA_HOME%\bin` al `PATH`. Abre una terminal nueva y verifica:

```powershell
java -version
.\mvnw.cmd --version
docker info
docker compose version
```

La salida de `java -version` debe mostrar 21 o 25. El POM compila con `--release 21`, asi que JDK 25 genera bytecode compatible con Java 21; no se usan APIs exclusivas de Java 25. La imagen de ejecucion contiene JRE 25. Si hay varias versiones, `.\mvnw.cmd --version` indica cual utiliza Maven. No se necesita Maven instalado: `mvnw.cmd` descarga y usa la version fijada por el wrapper.

## Construccion y pruebas

Desde una copia limpia del repositorio:

```powershell
.\mvnw.cmd clean test package
```

El comando ejecuta las pruebas, construye el JAR y lo deja en `target/`. Las pruebas de PostgreSQL usan Testcontainers y por ello necesitan que Docker este iniciado.

## Inicio con Docker Compose

Se usa el nombre de proyecto `reto12` para que los contenedores y el volumen de esta guia queden separados de otros ejercicios que compartan la carpeta. El volumen `reto12_datos_academicos` conserva la base al detener o quitar los contenedores.

```powershell
docker compose -p reto12 build
docker compose -p reto12 up -d
docker compose -p reto12 ps
docker compose -p reto12 logs app
```

Espera a que la aplicacion termine su arranque. Confirma la disponibilidad antes de enviar peticiones:

```powershell
curl.exe -i http://localhost:8080/actuator/health
curl.exe -i http://localhost:8080/actuator/health/liveness
curl.exe -i http://localhost:8080/actuator/health/readiness
```

Los tres endpoints deben responder `200` con estado `UP`. Readiness incluye el chequeo de PostgreSQL. Las cuentas `docente/docente123`, `alumno/alumno123` y `admin/admin123` son unicamente credenciales publicas de laboratorio; no son apropiadas para produccion.

## Peticiones y respuestas reproducibles

Los siguientes scripts usan HTTP directamente, conservan la cookie de sesion para CSRF y verifican los codigos HTTP esperados. No requieren una extension de cliente HTTP ni IDE:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-api.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-security.ps1
```

El informe con resultados ejecutados y versiones observadas esta en [runtime-validation-report.md](./runtime-validation-report.md).

`demo-api.ps1` crea una matricula unica y muestra:

| Observacion | Peticion | Esperado |
|---|---|---:|
| Alta valida | `POST /api/v1/alumnos` | 201 |
| Lectura despues de crear | `GET /api/v1/alumnos/{id}` | 200 |
| Validacion de campos | `POST /api/v1/alumnos` con matricula, nombre y correo invalidos | 400, `DATOS_INVALIDOS` |
| Recurso inexistente | `GET /api/v1/alumnos/9223372036854775807` | 404, `ALUMNO_NO_ENCONTRADO` |
| Matricula repetida | `POST /api/v1/alumnos` con la matricula creada | 409, `MATRICULA_DUPLICADA` |

`demo-security.ps1` muestra dos causas distintas de rechazo:

| Peticion | Causa | Esperado |
|---|---|---:|
| `GET /api/v1/alumnos` sin autenticacion | Falta autenticacion | 401 |
| `GET /actuator/metrics` como `alumno` | Autenticado, pero no tiene rol ADMIN | 403 |

Para conservar el registro creado por el primer script, ejecutalo con `-KeepData`:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-api.ps1 -KeepData
```

Las peticiones mutables requieren tanto las credenciales de docente como el token CSRF de la misma sesion. Ejemplo manual con PowerShell y `curl.exe`:

```powershell
$csrf = curl.exe -sS -c .cookies.txt -u docente:docente123 http://localhost:8080/api/v1/csrf | ConvertFrom-Json
$matricula = "U12-" + [guid]::NewGuid().ToString("N").Substring(0, 12)
$body = @{ matricula = $matricula; nombre = "Estudiante Demo"; correo = "demo@example.com" } | ConvertTo-Json -Compress
curl.exe -i -b .cookies.txt -c .cookies.txt -u docente:docente123 `
  -H "X-CSRF-TOKEN: $($csrf.token)" -H "Content-Type: application/json" `
  --data-raw $body http://localhost:8080/api/v1/alumnos
Remove-Item .cookies.txt
```

## Fallo controlado de PostgreSQL y readiness

Con los servicios iniciados, ejecuta:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-readiness.ps1
```

El script comprueba primero readiness `UP`, detiene solo el contenedor PostgreSQL, observa readiness `DOWN` (HTTP 503) y liveness `UP`, y siempre intenta volver a iniciar PostgreSQL. Al recuperarse la base, readiness vuelve a `UP` sin reiniciar la aplicacion. No detengas la base manualmente sin ejecutar despues `docker compose -p reto12 start postgres`.

La prueba es una interrupcion temporal de disponibilidad, no una corrupcion ni eliminacion de datos. El volumen no se borra.

## Decision sobre la cache y acceso por propietario

La cache actual es local a cada proceso, en memoria y sin TTL. Para este laboratorio pequeno se conserva como demostracion: las consultas repetidas reducen lecturas de PostgreSQL y las escrituras invalidan las entradas. No es una cache compartida entre replicas, puede crecer sin limite y no detecta cambios hechos directamente en la base. Por ello no se debe tratar como fuente de verdad ni usar esta configuracion como cache de produccion; en un despliegue real se requiere limite de tamano/TTL, estrategia de invalidacion y, si hay varias instancias, un backend compartido o cache local con consistencia definida.

Mejora propuesta para datos personales: asociar cada alumno a un identificador estable del propietario (obtenido del principal autenticado, nunca de un `ownerId` enviado por el cliente); consultar y modificar mediante operaciones como `findByOwnerIdAndId` y `findAllByOwnerId`; y permitir acceso transversal solo a roles administrativos. Las claves de cache deben incluir ese propietario y las mutaciones deben invalidar sus entradas relacionadas. Esto evita que el rol general `ALUMNO` implique acceso a los registros de todos los alumnos.

## Cierre y conservacion de datos

Deten los servicios y elimina la red/los contenedores, conservando el volumen:

```powershell
docker compose -p reto12 down
docker volume inspect reto12_datos_academicos
```

No agregues `-v` si quieres conservar los datos. `docker compose -p reto12 down -v` elimina tambien el volumen y la base persistida; usalo solo cuando se quiera borrar expresamente todo el estado del ejercicio.
