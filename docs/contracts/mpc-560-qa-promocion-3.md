# MPC-560: promoción QA 3/3

Base: `origin/qa` 0e55c49, con PR #123 y #125. El CD, sus pruebas y la documentación B proceden
del PR #121 (f20c792); el modo Learner Lab y las pruebas de bootstrap proceden del PR #122
(ed06540). Las lecturas k6 B y sus validadores proceden de #119 y sus cambios posteriores en dev.
Se transfirieron únicamente los archivos y fragmentos necesarios para estas funciones.

Se conserva el smoke B de QA, `retry-gradle.sh`, el comportamiento A/C y el límite existente de
producción para A. El CD mantiene sus disparadores anteriores: no se añadieron cargas automáticas B.
El despliegue y las pruebas de carga B quedan bloqueados en producción. La validación remota B permite
lecturas revisadas y rechaza escrituras; la prueba local de escritura exige sus propias barreras.
No se promueven SonarQube, cambios ajenos de carga A ni ajustes de límites del API Gateway de dev.
La composición 78 y Kafka/gRPC permanecen deshabilitados en el despliegue B.

El CD valida secretos, digests ECR y estado aislado; ejecuta 77, 79, Flyway y 84, en ese orden,
y comprueba autoridad criptográfica y recuperación de tareas. Learner Lab requiere la excepción
expresa para datos sintéticos descrita en `.github/MODULE-B-LAB-QA.md`. Las pruebas con mocks no
demuestran permisos, conectividad ni recuperación reales en AWS.

Validación local: suite Python completa del pipeline, pruebas de fixtures, inspección k6 sin tráfico,
pruebas JavaScript de configuración y sintaxis YAML. Los archivos de la lista son los únicos de esta
promoción; se excluyen todos los artefactos previos.

Para staging en PowerShell, después de revisar la lista:

```powershell
Get-Content docs/contracts/mpc-560-qa-promocion-3.md |
  Where-Object { $_.StartsWith('STAGE: ') } |
  ForEach-Object { $_.Substring(7) } |
  git add --pathspec-from-file=-
```

## Archivos exactos

STAGE: docs/contracts/mpc-560-qa-promocion-3.md
STAGE: .github/BUILD-IMAGES.md
STAGE: .github/MODULE-B-DEPLOY.md
STAGE: .github/MODULE-B-LAB-QA.md
STAGE: .github/MODULE-B-QUALITY.md
STAGE: .github/scripts/bootstrap-module-b-crypto.py
STAGE: .github/scripts/deploy-environment.py
STAGE: .github/scripts/detect-changes.py
STAGE: .github/scripts/environment_layers.py
STAGE: .github/scripts/load-tests.py
STAGE: .github/scripts/module_b_backend_policies.py
STAGE: .github/scripts/module_b_lab_policies.py
STAGE: .github/scripts/module_b_preflight.py
STAGE: .github/scripts/tests/test_bootstrap_module_b_crypto.py
STAGE: .github/scripts/tests/test_deploy_environment.py
STAGE: .github/scripts/tests/test_detect_changes.py
STAGE: .github/scripts/tests/test_load_tests.py
STAGE: .github/scripts/tests/test_module_b_backend_policies.py
STAGE: .github/scripts/tests/test_module_b_initial_deploy.py
STAGE: .github/scripts/tests/test_module_b_lab_policies.py
STAGE: .github/scripts/tests/test_module_b_preflight.py
STAGE: .github/workflows/cd.yml
STAGE: .github/workflows/load-tests.yml
STAGE: tests/load/MPC-728-PEO.md
STAGE: tests/load/MPC-730.md
STAGE: tests/load/MPC-732.md
STAGE: tests/load/export_module_b_fixture.py
STAGE: tests/load/lib/module-b-academic.js
STAGE: tests/load/lib/module-b-config.js
STAGE: tests/load/lib/module-b-session.js
STAGE: tests/load/lib/session-state.js
STAGE: tests/load/module-b-local-read-smoke.js
STAGE: tests/load/module-b-local-write.js
STAGE: tests/load/module-b-seed.json
STAGE: tests/load/module-b.js
STAGE: tests/load/module_b_fixture.py
STAGE: tests/load/test-module-b-academic.mjs
STAGE: tests/load/test-module-b-config.mjs
STAGE: tests/load/test-module-b-fixture.json
STAGE: tests/load/test_module_b_fixture.py
STAGE: tests/load/test_module_b_k6.py
