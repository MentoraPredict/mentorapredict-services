# Auditoría de calidad del módulo B (MPC-585)

Alcance: `people-service` (PEO) y `academic-service` (ACA), en la rama
`feat/MPC-559-module-b-ci-cd`. Esta auditoría describe la configuración existente; no acredita
una ejecución nueva de los servicios ni un resultado remoto de SonarQube o k6.

## Controles de CI

[`ci.yml`](workflows/ci.yml) usa [`detect-changes.py`](scripts/detect-changes.py) para seleccionar
servicios y dependientes de librerías compartidas. Ambos servicios heredan las convenciones de
Gradle: compilación, Spotless, Checkstyle, Error Prone y NullAway; el análisis completo incluye
SpotBugs. JUnit ejecuta pruebas unitarias y las suites `ArquitecturaHexagonalTest` de ArchUnit.
Las pruebas de integración usan el source set `integrationTest` y Testcontainers. En PR hacia
`dev`, las pruebas unitarias y funcionales solo se ejecutan si se habilitan respectivamente las
variables `CI_UNITARIAS_EN_DEV` y `CI_FUNCIONALES_EN_DEV`; hacia `qa` y `main` están habilitadas.

JaCoCo genera XML a partir de pruebas unitarias. Tras esas pruebas,
[`verify-quality-gates.py`](scripts/verify-quality-gates.py) exige que ArchUnit haya ejecutado
pruebas y que la cobertura de **líneas de dominio** alcance el 80 %. En la auditoría se leyeron
reportes locales existentes: PEO 61/61 líneas (100 %) y ACA 146/152 (96,05 %). Son resultados
previos, sin una nueva ejecución ni evidencia de que correspondan al código o entorno actuales.

## SonarQube

[`sast.yml`](workflows/sast.yml) compila y ejecuta pruebas unitarias antes de analizar el repositorio
y esperar el quality gate. CI lo invoca en PR hacia `qa` o `main` del mismo repositorio. Se analiza
una vez por cada integrante que habilitó su ambiente (`MOD-A-QA`, `MOD-B-QA` o `MOD-C-QA` con
`SONAR_ENABLED`), en su propio proyecto del SonarQube de la materia; si nadie lo habilitó, se omite el
análisis. El resultado informa y solo bloquea si la variable `SONAR_BLOCKING` es `true`. El gate
(`QA-26-27-Gate`) lo define el servidor de la materia, no este repositorio; la guía está en
[`docs/sonarqube.md`](../docs/sonarqube.md).

[`sonar-project.properties`](../sonar-project.properties) importa los XML JaCoCo de unitarias;
excluye infraestructura, interfaces, clases `*Application.java` e `infra/` de cobertura. La métrica
de Sonar combina líneas y condiciones y su alcance no equivale al 80 % de líneas de dominio del
script de CI. Por tanto, los reportes locales anteriores no verifican ni refutan el 51,5 %
académico comunicado. Véase la [definición oficial de cobertura](https://docs.sonarsource.com/sonarqube-server/2025.1/user-guide/code-metrics/metrics-definition).

Se comunicaron nueve hallazgos High de posible ambigüedad de beans, pero no se dispuso de sus
ubicaciones, reglas ni trazas. PEO y ACA tienen aplicaciones Spring en paquetes distintos; el
[escaneo por defecto](https://docs.spring.io/spring-boot/reference/using/using-the-springbootapplication-annotation.html)
parte del paquete de cada aplicación. Una coincidencia entre contextos independientes podría ser un
falso positivo; solo la revisión de cada hallazgo y sus configuraciones activas permite determinar
si existe una ambigüedad real. No se han clasificado ni suprimido hallazgos.

## Carga remota

[`load-tests.yml`](workflows/load-tests.yml) admite B mediante selección explícita y comprueba la
configuración y disponibilidad del entorno antes de ejecutar k6. Los PR hacia `qa` o `main` llaman
la carga con A por defecto; si no hay QA configurado, el PR puede informar que no se ejecutó.
Para B, los escenarios predeterminados son lecturas PEO `query`, `list` e `isolation`. Las lecturas
ACA requieren una política remota aprobada y fixtures válidos; el escenario de denegación entre
tenants y las escrituras PEO permanecen bloqueados por sus contratos pendientes. La ausencia de QA
o de una ejecución no constituye un resultado de rendimiento.
