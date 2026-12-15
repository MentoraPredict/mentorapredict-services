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

La configuración de SonarQube de dev no forma parte de esta promoción. No se afirma un análisis ni un resultado remoto de SonarQube para QA.

## Carga remota

[`load-tests.yml`](workflows/load-tests.yml) admite B mediante selección explícita y comprueba la
configuración y disponibilidad del entorno antes de ejecutar k6. Esta promoción no añade llamadas
automáticas de carga B al CI ni al CD; su ejecución requiere selección explícita.
Para B, los escenarios predeterminados son lecturas PEO `query`, `list` e `isolation`. Las lecturas
ACA requieren una política remota aprobada y fixtures válidos; el escenario de denegación entre
tenants y las escrituras PEO permanecen bloqueados por sus contratos pendientes. La ausencia de QA
o de una ejecución no constituye un resultado de rendimiento.
