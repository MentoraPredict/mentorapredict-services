# Análisis con SonarQube (SAST)

El repositorio se analiza con el **SonarQube de la materia** y su Quality Gate `QA-26-27-Gate`. No hay
un servidor propio: la dirección del servidor es la misma para todo el equipo y **la cuenta es de cada
integrante**, con su proyecto y su token.

| Se comparte | Es de cada integrante |
| --- | --- |
| La dirección del servidor | Usuario y contraseña |
| El workflow y `sonar-project.properties` | Project key y nombre del proyecto |
| El Quality Gate | Token |

## 1. En SonarQube (cada integrante)

1. Entra con tu usuario `nombre.apellido` y cambia la contraseña temporal.
2. **Projects > Create Project > Local project**, con la rama principal `main`:

   | Campo | Valor |
   | --- | --- |
   | Project display name | `QA2627 - Apellido - Proyecto` |
   | Project key | `qa2627-apellido-proyecto` |

   El Quality Gate se asigna solo.
3. **My Account > Security > Generate Tokens**, tipo **Global Analysis Token**. Se muestra una sola vez.
   No lo escribas en ningún archivo del repositorio ni lo compartas.

Cada repositorio necesita **su propio proyecto**: `services` usa `qa2627-apellido-proyecto` y `clients`
usa `qa2627-apellido-proyecto-clients`. Con la misma clave, el análisis de uno reemplaza al del otro.
El mismo token sirve para los dos.

## 2. En GitHub (en cada repositorio)

Hace falta permiso de administración del repositorio.

**Una vez para todo el equipo**, en *Settings > Secrets and variables > Actions > Variables*:

| Nombre | Valor |
| --- | --- |
| `CI_SONARQUBE` | `true` para que el CI haga el análisis. **Sin ella, el análisis no corre**: el check *10. Análisis SAST* queda omitido |
| `SONAR_HOST_URL` | La dirección `https` del servidor de la materia. Si cambia, solo se cambia aquí |
| `SONAR_BLOCKING` | No la crees todavía. Con `true`, el análisis bloquea el merge |

**Cada integrante**, en *Settings > Environments*, usa un ambiente y solo uno:

| Ambiente | Integrante |
| --- | --- |
| `MOD-A-QA` | |
| `MOD-B-QA` | |
| `MOD-C-QA` | |

| Nombre | Tipo | Valor |
| --- | --- | --- |
| `SONAR_ENABLED` | Variable | `true`. Sin ella, no se analiza con tu cuenta |
| `SONAR_PROJECT_KEY` | Variable | Tu Project key de este repositorio |
| `SONAR_PROJECT_NAME` | Variable | Opcional: el nombre del proyecto |
| `SONAR_TOKEN` | Secreto | Tu token |
| `SONAR_READ_TOKEN` | Secreto | Opcional: un *User Token*, si el resumen dice que no pudo leer el detalle |

No crees `SONAR_HOST_URL` en el ambiente: taparía la del repositorio. Si el ambiente limita las ramas
de despliegue, agrega `refs/pull/*/merge`; si no, GitHub rechaza el trabajo en un PR. Con eso, un PR
de este repositorio puede llegar a los demás secretos de ese ambiente.

## 3. Qué hace el CI

El workflow *Análisis SAST* es **opcional**: corre solo si la variable `CI_SONARQUBE` del repositorio es `true`. Con ella, corre en los **pull requests a `qa` y a `main`**, y a mano cuando ya está
en `main`. No corre en los PR a `dev`. La edición del servidor guarda un solo historial por proyecto,
así que el dashboard muestra el último análisis, venga de `qa` o de `main`: toma las capturas de la
entrega después del PR a `main`.

Analiza una vez por cada integrante activado: si lo activó uno, se hace un análisis; si lo activaron
dos, dos. En el PR aparece un check *SonarQube MOD-X* por cada uno.
Antes de analizar compila todo y corre las pruebas unitarias, que generan la cobertura de JaCoCo.

**No bloquea el merge.** Si el gate no se cumple o el servidor no responde, el check deja una
advertencia y *Resultado de CI* lo anota. La decisión de bloquear está pendiente; para activarlo basta
crear `SONAR_BLOCKING` con `true`. Un fallo al compilar o en las pruebas sí falla el CI, como siempre.

El resumen de la ejecución tiene la tabla del informe de la materia, las condiciones del gate
separadas en código nuevo y todo el código, y los hallazgos con archivo, línea y regla. **El
repositorio es público: cualquiera puede leer ese resumen.**

## 4. El Quality Gate

| Código | Falla si |
| --- | --- |
| Nuevo | Hay algún issue; quedan hotspots sin revisar; cobertura menor de 80 %; duplicación mayor de 3 % |
| Todo | Hay issues Blocker o High; cobertura menor de 60 %; duplicación mayor de 5 %; algún rating (Maintainability, Reliability o Security) peor que B |

El código nuevo se mide desde la versión anterior: usa una `sonar.projectVersion` nueva en cada
análisis (ver *Desde tu computadora*). Los hotspots se revisan en la web, en la pestaña *Security Hotspots*.

**Alcance de la cobertura.** No se mide la cobertura de `infrastructure`, `interfaces`, las clases `*Application` ni las carpetas fuera de `services` y `libs`; sí se analizan. El instructivo pide la cobertura de todo el código: conviene
confirmar estas exclusiones con la docente antes de entregar.

## 5. Desde tu computadora

En la raíz del repositorio y en la rama `main`, con tus datos:

El plugin de Gradle no lee `sonar-project.properties`, así que los datos van en el comando. En
PowerShell.

**Primero consulta la última versión analizada.** Necesita un *User Token* (**My Account > Security**);
el de análisis puede no tener permiso para consultar:

```powershell
(Invoke-RestMethod "<URL>/api/project_analyses/search?project=<TU_CLAVE>&ps=1" -Headers @{ Authorization = "Bearer <TU_USER_TOKEN>" }).analyses | Select-Object projectVersion, date
```

También se ve en la web, en la cabecera del *Overview* del proyecto (*Version 1.0*).

**Después analiza con la versión siguiente.** Si la consulta no devuelve nada, usa `1.0`; si no, suma
uno al último número (`1.0`, `1.1`, `1.2`). En una sola línea:

```powershell
.\gradlew.bat test jacocoTestReport sonar "-Dsonar.host.url=<URL>" "-Dsonar.token=<TU_TOKEN>" "-Dsonar.projectKey=<TU_CLAVE>" "-Dsonar.projectName=<TU_NOMBRE>" "-Dsonar.projectVersion=<VERSION>" --no-configuration-cache
```

Con una versión nueva en cada ejecución, *código nuevo* son los cambios desde el análisis anterior.
`-Dsonar.projectVersion` tiene prioridad sobre `gradle/sonar.gradle`, así que desde tu computadora no
hace falta editar archivos. El CI usa la versión de `sonar-project.properties`: súbela ahí y en
`gradle/sonar.gradle` con un PR.

El plugin solo se descarga cuando el comando incluye la tarea `sonar`, así que escribe su nombre
completo y no una abreviatura.

## 6. Problemas frecuentes

| Síntoma | Causa y solución |
| --- | --- |
| `403` con `ERR_NGROK_725` | El túnel del servidor agotó su ancho de banda. Avisa al grupo del curso |
| `401` o *Not authorized* | Token mal copiado o revocado. Genera otro |
| *You're not authorized to analyze this project* | La clave no es la del proyecto que creaste |
| El check dice que falta configuración | Revisa el paso *Sondear SonarQube* del ambiente |
| La cobertura sale 0 % | No se generó el reporte de las pruebas antes de analizar |
