# MPC-728: PEO k6

`module-b.js` implements query, list, register, update and isolation. `PROFILE=load` uses 50 total constant VUs for five minutes, divided among all selected scenarios, including explicitly authorized writes. `smoke` uses five total VUs for 30 seconds. `SCENARIOS` selects a comma-separated subset; by default it is `query,list,isolation`. Writes in smoke or load require an explicit `TARGET_ENV=local` or `qa`, `ALLOW_SYNTHETIC_WRITES=yes`, `WRITE_PEO_URL` exactly matching the approved `PEO_URL`, `WRITE_JOURNAL_ACK=yes`, and a unique `RUN_ID`. Local PEO and Identity origins must be loopback; QA uses HTTPS. Declared `prod` permits only smoke reads, even if write authorization is also supplied. These checks cannot independently distinguish a remote production origin mislabeled as QA: verify the approved target, routing and credentials externally before enabling writes; without that evidence the run is blocked.

Set `PEO_URL` to the single HTTPS origin, `IDENTITY_URL_A` and `IDENTITY_URL_B` to each installation's origin, and `TENANT_A` / `TENANT_B` to the authoritative distinct Identity institution UUIDs. Remote Identity requires HTTPS; loopback HTTP is allowed only for local Identity. Install the appropriate CA in the system trust store used by k6; never disable certificate verification. Privately set `LOAD_USERNAME_A`, `LOAD_PASSWORD_A`, `LOAD_USERNAME_B`, `LOAD_PASSWORD_B` to dedicated authorized accounts, never rector. Each VU keeps separate Identity sessions and rotates refresh tokens in memory. Setup checks both logins, tenant claims and own-fixture reads.

Export a previously verified MPC-730 inventory to a private file, outside the repository, without overwriting or changing that inventory:

```powershell
python tests/load/export_module_b_fixture.py <inventory.sqlite> | Set-Content -Encoding utf8 <private-fixture.json>
```

Set `FIXTURE_FILE` to that file, using a path relative to `tests/load/module-b.js` or an absolute path. The fixture contains IDs only. Precheck and approve endpoint topology and both Identity issuers: a shared URL alone cannot prove a shared backend. Academic facade scenarios and their local-policy restrictions are documented in MPC-732.md.

A future authorized run uses `k6 run tests/load/module-b.js` with the variables above. For any write run, configure a private durable k6 log destination and unique `RUN_ID` before acknowledging `WRITE_JOURNAL_ACK=yes`. Records contain synthetic operation keys, tenant aliases and returned IDs; they contain no JWT or body. An intent is logged before each write, followed by confirmed or indeterminate outcome; do not retry indeterminate POSTs. Keep the original MPC-730 SQLite inventory unchanged and match tenant aliases and update IDs against its confirmed rows and the exported fixture. Reconcile each journal key: pair its intent with its confirmed or indeterminate record, then record confirmed new IDs separately alongside the run ID; an intent without a result is indeterminate. Compare confirmed IDs and updates with authorized persistence evidence. Do not insert run results into the fixture inventory or treat the original 200 rows as proof of later writes. A process crash or log sink failure can lose journal records, and k6 cannot guarantee a durable write-ahead journal or even prove all intents were recorded. Durable recovery of every confirmed or uncertain write remains blocked until an external journal with acknowledged durable writes is integrated; a clean metric result alone is not proof of zero lost writes. Preserve and review the logs privately. The PUT and POST response plus v1 GET prove only existence, not the saved plaintext or cryptographic authenticity; there is no approved decrypt oracle. Do not claim full write integrity until one exists.

`peo_end_to_end_ms` records client wall time by operation (median, p95, p99); `peo_samples` counts requests and reports rate, `peo_http_5xx` reports 5xx rate, and checks, VUs and iteration metrics are included in the k6 summary. Setup, sessions and reconciliation reads are excluded from operation latency. For isolation, the other tenant's IDs must return 404 and an empty ID-filtered list. The list scenario also rejects known other-tenant IDs. This checks the selected IDs and page, not all possible tenant data or topology. Thresholds follow the reference numbers in MPC-730.md; production Gateway certification additionally requires validated requirements and instrumentation. Session errors and functional checks fail the run. Inspect interrupted iterations and reconcile logs before accepting a result.

Offline validation:

```powershell
node tests/load/test-module-b-config.mjs
python -m unittest discover -s tests/load -p test_module_b_k6.py -v
k6 inspect -e LOAD_USERNAME=test-only -e LOAD_PASSWORD=test-only tests/load/module-a.js
```
