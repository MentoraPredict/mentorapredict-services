# Permission catalogue v2 — MPC-721

Status: **implemented in `identity-service` (MPC-721).** It replaces `permissions-v1.md`. The permissions and what each base role has come from [base-role-permissions-v1.md](base-role-permissions-v1.md), whose open points (section 7) are still to be confirmed. Who evaluates them is decided in [permission-evaluation-decision.md](permission-evaluation-decision.md).

A code has the form `<service>.<resource>.<action>`, in lowercase. The service prefix is the code of the service that enforces it (`ten` for `tenant-service`). The actions are `read`, `create`, `update`, `delete`, `approve` and `revoke`; none of them implies another. A permission is a grant inside one institution; it never crosses the `tid` of the token and it is never a platform permission (`PLT_*` roles do not use this catalogue).

`identity-service` keeps the table below identical to its code, and a test fails if they differ. This table is generated from the matrix: edit the matrix, then this table and `BaseRolePermissions` in the same change.

- **Ceiling.** The widest scopes any base role has for the permission. A direct grant or a custom role can never go beyond them (rule 1 of the matrix).
- **Base roles.** Who has it and with which scopes. Scopes: `i` institution, `c` classes taught, `t` tutored paralelo, `h` represented students, `p` own records, `b` technical baccalaureate, `g` public.
- **Custom role.** `yes` if a custom role (`CUSTOM:<uuid>`) may hold the permission. Sensitive data (`peo.person-sensitive.*`, `wel.case.*`) is only for the base role `DEC`.

| Permission | Ceiling | Base roles | Custom role |
| --- | --- | --- | --- |
| `aca.plan.approve` | i | `AUT`·i | yes |
| `aca.plan.create` | i | `ADM`·i | yes |
| `aca.plan.delete` | i | `ADM`·i | yes |
| `aca.plan.read` | i,t,h,p | `ADM`·i `AUT`·i `SEC`·i `INS`·i `DOC`·t,p `EST`·p `REP`·h `DEC`·i `CTE`·i | yes |
| `aca.plan.update` | i | `ADM`·i | yes |
| `agr.record.approve` | b | `CTE`·b | yes |
| `agr.record.create` | c,p,b | `DOC`·c `EST`·p `CTE`·b | yes |
| `agr.record.read` | i,c,h,p,b | `ADM`·i `AUT`·i `DOC`·c `EST`·p `REP`·h `CTE`·b | yes |
| `agr.record.update` | i,c,b | `ADM`·i `DOC`·c `CTE`·b | yes |
| `anl.finance-report.read` | i | `ADM`·i `AUT`·i `FIN`·i | yes |
| `anl.report.read` | i,c,t,b | `ADM`·i `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `DEC`·i `CTE`·b | yes |
| `att.attendance.create` | i,c | `INS`·i `DOC`·c | yes |
| `att.attendance.read` | i,c,t,h,p,b | `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i `CTE`·b | yes |
| `att.attendance.update` | i,c | `INS`·i `DOC`·c | yes |
| `att.config.read` | i | `ADM`·i | yes |
| `att.config.update` | i | `ADM`·i | yes |
| `att.justification.approve` | i,t | `AUT`·i `INS`·i `DOC`·t | yes |
| `att.justification.create` | h | `REP`·h | yes |
| `att.justification.read` | i,c,t,h,p,b | `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i `CTE`·b | yes |
| `aud.log.read` | i,h,p | `ADM`·i `AUT`·i `REP`·h `DEC`·p | yes |
| `aul.activity.approve` | c | `DOC`·c | yes |
| `aul.activity.create` | c,b | `DOC`·c `CTE`·b | yes |
| `aul.activity.read` | c,h,p,b | `DOC`·c `EST`·p `REP`·h `CTE`·b | yes |
| `aul.activity.update` | c,b | `DOC`·c `CTE`·b | yes |
| `aul.classroom.approve` | i | `AUT`·i | yes |
| `aul.classroom.create` | i,b | `ADM`·i `CTE`·b | yes |
| `aul.classroom.read` | i,c,t,h,p,b | `ADM`·i `AUT`·i `SEC`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i `CTE`·b | yes |
| `aul.classroom.update` | i,b | `ADM`·i `CTE`·b | yes |
| `aul.progress.read` | i,t,h | `AUT`·i `DOC`·t `REP`·h `DEC`·i | yes |
| `aul.submission.create` | p | `EST`·p | yes |
| `aul.submission.read` | c,p | `DOC`·c `EST`·p | yes |
| `aul.submission.update` | c,p | `DOC`·c `EST`·p | yes |
| `bil.charge.approve` | i | `FIN`·i | yes |
| `bil.charge.create` | i | `FIN`·i | yes |
| `bil.charge.delete` | i | `FIN`·i | yes |
| `bil.charge.read` | i,h | `AUT`·i `REP`·h `FIN`·i | yes |
| `bil.charge.update` | i | `FIN`·i | yes |
| `bil.config.read` | i | `ADM`·i | yes |
| `bil.config.update` | i | `ADM`·i | yes |
| `bil.payment.create` | i,h | `REP`·h `FIN`·i | yes |
| `bil.payment.read` | i,h | `REP`·h `FIN`·i | yes |
| `cnv.certificate.read` | i | `SEC`·i | yes |
| `cnv.config.approve` | i | `AUT`·i | yes |
| `cnv.config.create` | i | `ADM`·i | yes |
| `cnv.config.read` | i | `ADM`·i `AUT`·i | yes |
| `cnv.config.update` | i | `ADM`·i | yes |
| `cnv.incident.approve` | i | `AUT`·i | yes |
| `cnv.incident.create` | i,c,t | `INS`·i `DOC`·c,t | yes |
| `cnv.incident.read` | i,c,t,h,p | `AUT`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i | yes |
| `cnv.incident.update` | i,t | `INS`·i `DOC`·t | yes |
| `cnv.statement.create` | h,p | `EST`·p `REP`·h | yes |
| `cnv.support-report.create` | i | `DEC`·i | yes |
| `dcm.comment.create` | p | `ADM`·p `AUT`·p `SEC`·p `INS`·p `DOC`·p `EST`·p `REP`·p `DEC`·p `FIN`·p `CTE`·p | yes |
| `dcm.content.read` | g | `ADM`·g `AUT`·g `SEC`·g `INS`·g `DOC`·g `EST`·g `REP`·g `DEC`·g `FIN`·g `CTE`·g | yes |
| `dir.connector.create` | i | `ADM`·i | yes |
| `dir.connector.read` | i | `ADM`·i | yes |
| `dir.connector.update` | i | `ADM`·i | yes |
| `doc.document.approve` | i | `AUT`·i | yes |
| `doc.document.create` | i,c,t,b | `ADM`·i `SEC`·i `DOC`·c,t `DEC`·i `FIN`·i `CTE`·b | yes |
| `doc.document.read` | i,c,t,h,p,b | `ADM`·i `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i `FIN`·i `CTE`·b | yes |
| `doc.document.update` | i | `ADM`·i | yes |
| `enr.enrollment.approve` | i | `AUT`·i | yes |
| `enr.enrollment.create` | i,h | `SEC`·i `REP`·h | yes |
| `enr.enrollment.read` | i,t,h,p | `ADM`·i `AUT`·i `SEC`·i `DOC`·t `EST`·p `REP`·h `DEC`·i `FIN`·i | yes |
| `enr.enrollment.update` | i,h | `ADM`·i `SEC`·i `REP`·h | yes |
| `grd.config.read` | i | `ADM`·i | yes |
| `grd.config.update` | i | `ADM`·i | yes |
| `grd.grade.approve` | i | `AUT`·i | yes |
| `grd.grade.create` | c | `DOC`·c | yes |
| `grd.grade.read` | i,c,t,h,p,b | `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i `CTE`·b | yes |
| `grd.grade.update` | c | `DOC`·c | yes |
| `idn.access-method.create` | i | `ADM`·i | yes |
| `idn.access-method.delete` | i | `ADM`·i | yes |
| `idn.access-method.read` | i | `ADM`·i `AUT`·i | yes |
| `idn.access-method.update` | i | `ADM`·i | yes |
| `idn.account.create` | i | `ADM`·i | yes |
| `idn.account.delete` | i | `ADM`·i | yes |
| `idn.account.read` | i | `ADM`·i `AUT`·i | yes |
| `idn.account.update` | i | `ADM`·i | yes |
| `idn.grant.create` | i | `ADM`·i | yes |
| `idn.grant.delete` | i | `ADM`·i | yes |
| `idn.grant.read` | i | `ADM`·i `AUT`·i | yes |
| `idn.history.create` | i | `ADM`·i | yes |
| `idn.history.read` | i | `ADM`·i `AUT`·i | yes |
| `idn.profile.read` | p | `ADM`·p `AUT`·p `SEC`·p `INS`·p `DOC`·p `EST`·p `REP`·p `DEC`·p `FIN`·p `CTE`·p | yes |
| `idn.profile.update` | p | `ADM`·p `AUT`·p `SEC`·p `INS`·p `DOC`·p `EST`·p `REP`·p `DEC`·p `FIN`·p `CTE`·p | yes |
| `idn.role-assignment.create` | i | `ADM`·i | yes |
| `idn.role-assignment.delete` | i | `ADM`·i | yes |
| `idn.role-assignment.read` | i | `ADM`·i `AUT`·i | yes |
| `idn.role.create` | i | `ADM`·i | yes |
| `idn.role.delete` | i | `ADM`·i | yes |
| `idn.role.read` | i | `ADM`·i `AUT`·i | yes |
| `idn.role.update` | i | `ADM`·i | yes |
| `idn.session.read` | i | `ADM`·i | yes |
| `idn.session.revoke` | i | `ADM`·i | yes |
| `idn.support-access.approve` | i | `ADM`·i | yes |
| `idn.support-access.read` | i | `ADM`·i `AUT`·i | yes |
| `ind.record.approve` | b | `CTE`·b | yes |
| `ind.record.create` | c,p,b | `DOC`·c `EST`·p `CTE`·b | yes |
| `ind.record.read` | i,c,h,p,b | `ADM`·i `AUT`·i `DOC`·c `EST`·p `REP`·h `CTE`·b | yes |
| `ind.record.update` | i,c,b | `ADM`·i `DOC`·c `CTE`·b | yes |
| `itg.connector.create` | i | `ADM`·i | yes |
| `itg.connector.read` | i | `ADM`·i `AUT`·i | yes |
| `itg.connector.update` | i | `ADM`·i | yes |
| `itg.payment-gateway.read` | i | `FIN`·i | yes |
| `itg.payment-gateway.update` | i | `FIN`·i | yes |
| `msg.message.approve` | i | `AUT`·i | yes |
| `msg.message.create` | i,c,t,p,b | `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·p `DEC`·i `FIN`·i `CTE`·b | yes |
| `msg.message.read` | i,c,t,h,p,b | `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i `FIN`·i `CTE`·b | yes |
| `msg.preference.read` | p | `EST`·p `REP`·p | yes |
| `msg.preference.update` | p | `EST`·p `REP`·p | yes |
| `msg.template.create` | i | `ADM`·i | yes |
| `msg.template.read` | i | `ADM`·i | yes |
| `msg.template.update` | i | `ADM`·i | yes |
| `peo.data-right.create` | h | `REP`·h | yes |
| `peo.person-minimal.read` | i,b | `FIN`·i `CTE`·b | yes |
| `peo.person-sensitive.read` | i | `DEC`·i | no |
| `peo.person.create` | i | `ADM`·i `SEC`·i | yes |
| `peo.person.delete` | i | `ADM`·i | yes |
| `peo.person.read` | i,c,t,h,p | `ADM`·i `AUT`·i `SEC`·i `INS`·i `DOC`·c,t `EST`·p `REP`·h `DEC`·i | yes |
| `peo.person.update` | i,h,p | `ADM`·i `SEC`·i `EST`·p `REP`·h | yes |
| `rsk.risk-aggregate.read` | i | `ADM`·i | yes |
| `rsk.risk.read` | i,c,t | `AUT`·i `INS`·i `DOC`·c,t `DEC`·i | yes |
| `rsk.risk.update` | i,t | `DOC`·t `DEC`·i | yes |
| `rsk.threshold.read` | i | `ADM`·i | yes |
| `rsk.threshold.update` | i | `ADM`·i | yes |
| `tec.program.approve` | b | `CTE`·b | yes |
| `tec.program.create` | c,p,b | `DOC`·c `EST`·p `CTE`·b | yes |
| `tec.program.read` | i,c,h,p,b | `ADM`·i `AUT`·i `SEC`·i `DOC`·c `EST`·p `REP`·h `CTE`·b | yes |
| `tec.program.update` | i,c,b | `ADM`·i `DOC`·c `CTE`·b | yes |
| `ten.institution.read` | i | `ADM`·i `AUT`·i `SEC`·i | yes |
| `ten.institution.update` | i | `ADM`·i | yes |
| `ten.module.read` | i | `ADM`·i `AUT`·i `SEC`·i `INS`·i `DOC`·i `EST`·i `REP`·i `DEC`·i `FIN`·i `CTE`·i | yes |
| `wel.case-summary.read` | i,t,h | `AUT`·i `DOC`·t `REP`·h | yes |
| `wel.case.approve` | i | `DEC`·i | no |
| `wel.case.create` | i | `DEC`·i | no |
| `wel.case.read` | i | `DEC`·i | no |
| `wel.case.update` | i | `DEC`·i | no |
| `wel.help-request.create` | p | `EST`·p | yes |
| `wel.referral.create` | i,c,t | `INS`·i `DOC`·c,t | yes |

## How it relates to roles

A custom role holds permission codes and no scope. Until the role editor can pick scopes, the scopes it gets are the ceiling of each permission. A custom role can be assigned to a person, and `GET /v1/me/permissions` answers its permissions (MPC-722); enforcing them in each service is the work of MPC-724, so until then it grants nothing by itself.

## Mapping from catalogue v1

The migration `V23__permission_catalogue_v2.sql` rewrites the custom roles that used the 15 codes of v1.

| v1 | v2 |
| --- | --- |
| `idn.account.create`, `idn.role.read`, `idn.access-method.read`, `idn.session.revoke` | Same code |
| `peo.person.read`, `grd.grade.read`, `att.attendance.read`, `aud.log.read` | Same code |
| `idn.role.manage` | `idn.role.create`, `idn.role.update`, `idn.role.delete` |
| `idn.access-method.manage` | `idn.access-method.create`, `idn.access-method.update`, `idn.access-method.delete` |
| `tnt.institution.read` | `ten.institution.read` |
| `tnt.institution.manage` | `ten.institution.update` |
| `peo.person.manage` | `peo.person.create`, `peo.person.update`, `peo.person.delete` |
| `grd.grade.record` | `grd.grade.create`, `grd.grade.update` |
| `att.attendance.record` | `att.attendance.create`, `att.attendance.update` |

## Open points

- The codes of modules B and C are a first guess: their owners must confirm or replace them before those services enforce them.
- Whether `idn.grant.*` and `idn.role-assignment.*` may also be limited to base roles, so nobody can give themselves more.
