# Base role permissions v1 — proposal for MPC-718

Status: **proposal, pending review of the open points in section 7.** The matrix is implemented in `identity-service` (MPC-721): `BaseRolePermissions` holds it, [permissions-v2.md](permissions-v2.md) lists the resulting catalogue, and tests keep both identical to this file. `identity-service` computes the effective permissions of a user from it (`GET /v1/me/permissions`, MPC-722); no service enforces them yet: that is MPC-724. [roles-v1.md](roles-v1.md) stays in force.

Source: section 5 of DOC-REQ-02 (the approved actor × service matrix), with rules RN-017, RN-023, RN-114, RN-201, RN-330, RN-335 and RN-337. Where this file splits or renames something of that matrix, section 6 says so. Who evaluates these grants is decided in [permission-evaluation-decision.md](permission-evaluation-decision.md).

## 1. The model, as in Odoo

The model follows the access control of Odoo, which the team already knows.

| Odoo | Here | What it means |
| --- | --- | --- |
| Group (`res.groups`) | Role: `ADM`, `DOC`, `EST`... and `CUSTOM:<uuid>` | A named set of grants given to users |
| Implied group (every internal user is also a basic user) | `INSTITUTION_MEMBER`, held by every valid token of the institution | What everybody can do, see section 3.1 |
| Access right (`ir.model.access`: read, write, create, unlink per model and group) | Permission: `<service>.<resource>.<action>` | Which action a role may do on which kind of record |
| Record rule (`ir.rule`: a filter on which records) | Scope: `i`, `c`, `t`, `h`, `p`, `b` | Which records inside that kind: all of the institution, my classes, my own... |
| Field-level group (`groups=` on a field) | Separate permission for sensitive fields, for example `peo.person-sensitive.read` | Sensitive data is its own permission, not a side effect of reading the person |
| Access level of an app in the user form (None, User, Manager) | Level shortcuts in the role editor, section 5 | A shortcut that ticks several actions at once |

Two things go beyond Odoo, and both come from DOC-REQ-02: a **direct permission or denial for one user** (HU-IDN-012; the denial wins), and an **institution-defined role** limited to this catalogue (HU-IDN-004).

A grant is a permission plus a set of scopes. It is written `grd.grade.read:c,t`: "may read grades of the classes they teach and of the paralelo they tutor". The permission is decided by `identity-service`. The scope is only named by it: each service turns the scope into records using its own data (which classes this teacher has, which students this guardian represents). `identity-service` knows neither.

## 2. Vocabulary

**Actions.** A permission code is `<service>.<resource>.<action>`, lowercase, with the service code as prefix (`ten`, not `tnt`; see section 6).

| Letter | Action | Notes |
| --- | --- | --- |
| R | `read` | |
| C | `create` | |
| U | `update` | Corrections of grades and attendance are updates with history (RN-023) |
| D | `delete` | Always a cancellation with a reason, never a physical delete of data (DOC-REQ-02) |
| A | `approve` | Approve, confirm or publish |
| V | `revoke` | Only `idn.session` |

Nothing implies anything else when it is evaluated: `update` does not give `read`. The role editor ticks `read` for you when you tick `update`, `delete` or `approve`, but what is stored is what was ticked. `create` never ticks anything: a teacher can create a referral without reading the cases.

**Scopes.**

| Scope | Records | Who decides which ones |
| --- | --- | --- |
| `i` | The whole institution (the `tid` of the token) | `identity-service`, with the row-level isolation of each database |
| `c` | Courses and classes the person teaches | academic-service, through the teaching assignments |
| `t` | The paralelo the person tutors | academic-service. A teacher who tutors nobody gets an empty set |
| `h` | The students linked to the person as legal representative | people-service |
| `p` | The person's own records | The `sub` of the token |
| `b` | Technical baccalaureate students and projects in their charge (only with `MOD-15`) | The service that holds the assignment |
| `g` | Public to everybody. Only `dcm.content.read` | |

Tutor, technical baccalaureate teacher and student, and the coexistence commission are **assignments, not roles** (DOC-REQ-02 section 3.1). They never appear in `roles`. The base role carries the extra scopes (`DOC` has `t` and `c`) and the assignment fills them or leaves them empty.

**Reading a cell.** A cell is a list of groups separated by spaces; each group is letters, a dot `·` and scopes. `CRU·c R·t` means create, read and update on `c`, and read on `t`. `—` means no access.

## 3. Rules

1. **The matrix is the ceiling.** A direct permission or a custom-role permission can only be a pair (permission, scope) that some base role has in section 4 (RN-337). Nothing skips the link between guardian and student, the confidentiality agreement (rule 8) or the separation between performance and conduct. Platform roles (`PLT_*`) are outside this catalogue and are never assignable.
2. **Direct grants add, denials subtract, and the denial wins** (RN-330, RN-335). Order: union of the grants of all the roles of the user and their direct grants, then remove what a denial covers. A denial of a permission without a scope removes all its scopes; a denial with a scope removes only that scope.
3. **Nobody deletes grades, attendance or audit records.** `grd.grade`, `att.attendance`, `att.justification` and `aud.log` have no `delete` action at all (RN-023).
4. **Performance and conduct are separate.** `grd` holds grades only; conduct is `cnv`. The coexistence commission does not read grades (RN-160).
5. **A teacher's `CRU` is limited to their subject and open period.** Outside that, it needs an approval by `AUT` (RN-017). This is a rule of the service, not a permission.
6. **`ADM`, `PLT_ADMIN` and the regulation roles see no student data** in `grd`, `att` and `wel`: `ADM` only holds the `config` resources there (DOC-REQ-02 note `cfg`). `ADM` sees how many cases exist in `wel`, not their content.
7. **Sensitive data is its own permission** (`peo.person-sensitive.read`, `wel.case.*`) and every read is audited (RN-068, RN-080).
8. **The confidentiality agreement is a precondition, not a permission** (RN-201, the `A·p` of the matrix). Until a user accepts the current agreement, their only grants are `idn.profile` and the baseline of section 3.1.
9. **A module that is switched off grants nothing.** A permission of a service whose module is not active in `tenant-service` is not effective, whatever the role.
10. **A role from another institution grants nothing.** Grants are only computed for the `tid` of the token.

### 3.1 Baseline of every member

Every valid token of the institution has these, with no role needed (the `INSTITUTION_MEMBER` authority that `identity-service` already uses for the change of password):

| Permission | Scopes |
| --- | --- |
| `idn.profile.read`, `idn.profile.update` | `p` |
| `dcm.content.read` | `g` |
| `dcm.comment.create` | `p` |
| `ten.module.read` (to be confirmed, see section 7) | `i` |

## 4. Catalogue and matrix

Roles: `ADM` institution administrator · `AUT` authority · `SEC` secretary · `INS` inspector · `DOC` teacher · `EST` student · `REP` legal representative · `DEC` DECE counsellor · `FIN` financial staff · `CTE` technical education coordinator. The permission is the resource plus the action letter, for example `grd.grade` with `R` is `grd.grade.read`.

### Module A

**IDN** (`identity-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `idn.account` | CRUD·i | R·i | — | — | — | — | — | — | — | — |
| `idn.role` | CRUD·i | R·i | — | — | — | — | — | — | — | — |
| `idn.role-assignment` (give and take roles) | RCD·i | R·i | — | — | — | — | — | — | — | — |
| `idn.grant` (direct permissions and denials) | RCD·i | R·i | — | — | — | — | — | — | — | — |
| `idn.access-method` | CRUD·i | R·i | — | — | — | — | — | — | — | — |
| `idn.session` | RV·i | — | — | — | — | — | — | — | — | — |
| `idn.support-access` (exceptional access of support) | RA·i | R·i | — | — | — | — | — | — | — | — |
| `idn.history` (history and notes of a user) | RC·i | R·i | — | — | — | — | — | — | — | — |
| `idn.profile` (baseline) | RU·p | RU·p | RU·p | RU·p | RU·p | RU·p | RU·p | RU·p | RU·p | RU·p |

**TEN** (`tenant-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `ten.institution` | RU·i | R·i | R·i | — | — | — | — | — | — | — |
| `ten.module` (baseline, to be confirmed) | R·i | R·i | R·i | R·i | R·i | R·i | R·i | R·i | R·i | R·i |

**AUD** (`audit-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `aud.log` | R·i | R·i | — | — | — | — | R·h | R·p | — | — |

**DIR, ITG, BIL, DCM**

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `dir.connector` (connector of the institution, no secrets) | CRU·i | — | — | — | — | — | — | — | — | — |
| `itg.connector` (including calendars) | CRU·i | R·i | — | — | — | — | — | — | — | — |
| `itg.payment-gateway` | — | — | — | — | — | — | — | — | RU·i | — |
| `bil.charge` (`D` is a void with a reason and a voiding receipt) | — | R·i | — | — | — | — | R·h | — | CRUDA·i | — |
| `bil.payment` | — | — | — | — | — | — | CR·h | — | CR·i | — |
| `bil.config` | RU·i | — | — | — | — | — | — | — | — | — |
| `dcm.content` (baseline) | R·g | R·g | R·g | R·g | R·g | R·g | R·g | R·g | R·g | R·g |
| `dcm.comment` (baseline) | C·p | C·p | C·p | C·p | C·p | C·p | C·p | C·p | C·p | C·p |

### Module B

**PEO** (`people-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `peo.person` (identification, contact, academic) | CRUD·i | R·i | CRU·i | R·i | R·c,t | RU·p | RU·h | R·i | — | — |
| `peo.person-minimal` (only the fields needed to bill or to follow a project) | — | — | — | — | — | — | — | — | R·i | R·b |
| `peo.person-sensitive` (health, special needs, social, family) | — | — | — | — | — | — | — | R·i | — | — |
| `peo.data-right` (ARCO requests) | — | — | — | — | — | — | C·h | — | — | — |

A student updates only their contact data, not the rest of `peo.person`.

**ACA** (`academic-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `aca.plan` (study plan, teaching assignments, timetable, calendar) | CRUD·i | RA·i | R·i | R·i | R·p,t | R·p | R·h | R·i | — | R·i |

**ENR** (`enrollment-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `enr.enrollment` | RU·i | RA·i | CRU·i | — | R·t | R·p | CRU·h | R·i | R·i | — |

**MSG** (`messaging-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `msg.message` (`A` approves mass sends and calls) | — | CRA·i | CR·i | CR·i | CR·c,t | R·p C·p | R·h C·p | CR·i | CR·i | CR·b |
| `msg.template` (templates and call rules) | CRU·i | — | — | — | — | — | — | — | — | — |
| `msg.preference` | — | — | — | — | — | RU·p | RU·p | — | — | — |

**WEL** (`welfare-service`, the DECE)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `wel.case` (the content of a case) | — | — | — | — | — | — | — | CRUA·i | — | — |
| `wel.case-summary` (authorized summary, no content) | — | R·i | — | — | R·t | — | R·h | — | — | — |
| `wel.referral` (refer a student to the DECE) | — | — | — | C·i | C·c,t | — | — | — | — | — |
| `wel.help-request` | — | — | — | — | — | C·p | — | — | — | — |

**CNV** (`coexistence-service`, conduct)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `cnv.incident` (a teacher reads only what they reported) | — | RA·i | — | CRU·i | CR·c,t U·t | R·p | R·h | R·i | — | — |
| `cnv.statement` (defence and appeal) | — | — | — | — | — | C·p | C·h | — | — | — |
| `cnv.support-report` | — | — | — | — | — | — | — | C·i | — | — |
| `cnv.certificate` (conduct certificates, summary only) | — | — | R·i | — | — | — | — | — | — | — |
| `cnv.config` (draft and approval of the code and catalogue) | CRU·i | RA·i | — | — | — | — | — | — | — | — |

The coexistence commission is an assignment: its members get `cnv.incident` `CRUA·i` and `cnv.statement`/`wel.referral` creation from the assignment, not from a role.

**DOC** (`document-service`; the prefix `doc` is the service, the role `DOC` is the teacher)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `doc.document` | CRU·i | RA·i | CR·i | R·i | CR·c,t | R·p | R·h | CR·i | CR·i | CR·b |

### Module C

While module C does not split the permissions by service, `cnt.*`, `asg.*` and `cue.*` use the `aul.*` rows, `atc.*` uses `att.*` and `rpt.*` uses `anl.*` (DOC-REQ-02 section 5).

**AUL** (`classroom-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `aul.classroom` (`A` opens and closes periods) | CRU·i | RA·i | R·i | — | R·c,t | R·p | R·h | R·i | — | CRU·b |
| `aul.activity` (contents, assignments, quizzes; `A` publishes) | — | — | — | — | CRUA·c | R·p | R·h | — | — | CRU·b |
| `aul.submission` (`U` of a teacher is grading, of a student is replacing before the deadline) | — | — | — | — | RU·c | CRU·p | — | — | — | — |
| `aul.progress` (progress of a student, never the files or drafts) | — | R·i | — | — | R·t | — | R·h | R·i | — | — |

A read by `AUT` or `DEC` of a classroom or of the progress of a student needs a recorded reason (RN-294).

**GRD** (`grading-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `grd.grade` (`A` closes the period and approves the records) | — | RA·i | R·i | R·i | CRU·c R·t | R·p | R·h | R·i | — | R·b |
| `grd.config` (scales, periods) | RU·i | — | — | — | — | — | — | — | — | — |

**ATT** (`attendance-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `att.attendance` | — | R·i | R·i | CRU·i | CRU·c R·t | R·p | R·h | R·i | — | R·b |
| `att.justification` | — | RA·i | R·i | RA·i | R·c,t A·t | R·p | CR·h | R·i | — | R·b |
| `att.config` (thresholds, schedules) | RU·i | — | — | — | — | — | — | — | — | — |

**RSK** (`risk-service`). Students and representatives never read the risk score (RN-086).

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `rsk.risk` (`U` is acknowledging it) | — | R·i | — | R·i | R·c,t U·t | — | — | RU·i | — | — |
| `rsk.risk-aggregate` (counts, no names) | R·i | — | — | — | — | — | — | — | — | — |
| `rsk.threshold` | RU·i | — | — | — | — | — | — | — | — | — |

**ANL** (`analytics-service`)

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `anl.report` | R·i | R·i | R·i | R·i | R·c,t | — | — | R·i | — | R·b |
| `anl.finance-report` | R·i | R·i | — | — | — | — | — | — | R·i | — |

**Technical baccalaureate** (`technical-service`, `agro-service`, `industrial-service`; only with `MOD-15`). For `DOC` and `EST` the scopes are empty unless the person has the assignment.

| Resource | ADM | AUT | SEC | INS | DOC | EST | REP | DEC | FIN | CTE |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `tec.program` | RU·i | R·i | R·i | — | CRU·c | CR·p | R·h | — | — | CRUA·b |
| `agr.record` | RU·i | R·i | — | — | CRU·c | CR·p | R·h | — | — | CRUA·b |
| `ind.record` | RU·i | R·i | — | — | CRU·c | CR·p | R·h | — | — | CRUA·b |

## 5. Role editor

The editor of custom roles lists, for each service, its resources with one box per action and, as in Odoo, a **level** that ticks several at once. A level is only a shortcut of the screen:

| Level | Ticks |
| --- | --- |
| None | Nothing |
| Reader | `read` |
| Operator | `read`, `create`, `update` |
| Manager | `read`, `create`, `update`, `delete` (where the resource has it) |
| Approver | Adds `approve` to any of the above |

For each ticked action the editor offers only the scopes that the matrix gives to that permission in some base role. A custom role can never be wider than the widest base role (rule 1). Sensitive permissions (`peo.person-sensitive.read`, `wel.case.*`) cannot be put in a custom role; for a direct grant see section 7.

## 6. Differences from the current catalogue

The 15 codes of catalogue v1 (`permissions-v1.md`, replaced by [permissions-v2.md](permissions-v2.md)) map like this. The migration `V23__permission_catalogue_v2.sql` rewrites the custom roles that use them.

| Current | New |
| --- | --- |
| `idn.account.create` | `idn.account.create` |
| `idn.role.read` | `idn.role.read` |
| `idn.role.manage` | `idn.role.create`, `idn.role.update`, `idn.role.delete` |
| `idn.access-method.read` | `idn.access-method.read` |
| `idn.access-method.manage` | `idn.access-method.create`, `.update`, `.delete` |
| `idn.session.revoke` | `idn.session.revoke` |
| `tnt.institution.read` | `ten.institution.read` |
| `tnt.institution.manage` | `ten.institution.update` |
| `peo.person.read` | `peo.person.read` |
| `peo.person.manage` | `peo.person.create`, `.update`, `.delete` |
| `grd.grade.read` | `grd.grade.read` |
| `grd.grade.record` | `grd.grade.create`, `grd.grade.update` |
| `att.attendance.read` | `att.attendance.read` |
| `att.attendance.record` | `att.attendance.create`, `att.attendance.update` |
| `aud.log.read` | `aud.log.read` |

Changes with respect to the actor × service matrix of DOC-REQ-02:

- `A` of `ATT` is split: `att.justification` carries the approval of absences, which is what `INS`, `AUT` and the tutor do. `att.attendance` has no `approve`.
- `ADM` has only configuration resources in `GRD` and `ATT`, as the note `cfg` says; the cell `R·i, U·i (cfg)` is read that way.
- The cells of module A that say `R·i` for `AUT` in `IDN` become read-only on each resource.
- Resources are finer than the matrix, which has one column per service. No actor gets more than the matrix gives.
- The prefix of tenant-service was `tnt` in catalogue v1 and is `ten` here, as the rule "the prefix is the code of the service" requires.

## 7. Open points

1. **`ten.module.read` for everybody.** The clients need to know which modules are active to draw their menus (MPC-655). The matrix gives `TEN` to few roles. Recommended: baseline for everybody.
2. **Restricted permissions.** Implemented as recommended: `peo.person-sensitive.read` and `wel.case.*` can only come from the base role `DEC`; a custom role cannot hold them. To decide: also forbid `idn.grant.*` and `idn.role-assignment.*` in custom roles and direct grants, so nobody can give themselves more (catalogue v1 let a custom role hold `idn.role.manage`, and v2 still lets it hold `idn.role.create`, `idn.role.update` and `idn.role.delete`).
3. **Tutor as scope or as role.** Here `DOC` has `t` and the tutor assignment fills it. The alternative is a `TUT` role, which DOC-REQ-02 rejects.
4. **`ADM` and student data.** `ADM` reads `peo.person` of the whole institution but not grades or attendance. Confirm.
5. **`aud.log.read` with scope `h`** (representative reads who accessed their students) needs `audit-service` to know the links. It can stay out of the first version.
6. **Module B and C codes** are a first guess: their owners must confirm or replace them before their services enforce them, as with the current catalogue.
7. **Scope `b` and `MOD-15`** depend on how the assignment is stored by module A.
