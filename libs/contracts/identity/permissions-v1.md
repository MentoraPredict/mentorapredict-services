# Permission catalogue v1 — proposal for MPC-90

Status: **proposal, pending review.** A custom role can only combine the
permissions listed here. `identity-service` rejects any other code, and a test
keeps this table and the code in `PermissionCatalogue` identical. Adding a
permission means editing both in the same change.

A code has the form `<service>.<resource>.<action>`, in lowercase. The service
prefix is the code of the service that enforces it. A permission is a grant
inside one institution; it never crosses the `tid` of the token and it is
never a platform permission (`PLT_*` roles do not use this catalogue).

| Permission | Allows |
| --- | --- |
| `idn.account.create` | Create institutional accounts and request their invitation. |
| `idn.role.read` | List the custom roles of the institution. |
| `idn.role.manage` | Create and change custom roles. |
| `idn.access-method.read` | Read how people of the institution sign in. |
| `idn.access-method.manage` | Enable, disable and order the sign-in methods. |
| `idn.session.revoke` | Revoke all the sessions of a user. |
| `tnt.institution.read` | Read the data and the active modules of the institution. |
| `tnt.institution.manage` | Change the data of the institution. |
| `peo.person.read` | Read the people registered in the institution. |
| `peo.person.manage` | Register and change people. |
| `grd.grade.read` | Read grades. |
| `grd.grade.record` | Record and change grades. |
| `att.attendance.read` | Read attendance. |
| `att.attendance.record` | Record and justify attendance. |
| `aud.log.read` | Read the audit log of the institution. |

## How it relates to roles

The base roles of [roles-v1.md](roles-v1.md) keep their own rules. This
catalogue only feeds the custom roles (`CUSTOM:<uuid>`). A custom role can be
assigned to a person; putting it in the tokens and evaluating its permissions in
each service are separate work, so until then it grants nothing by itself.

## Open points for review

- The codes of modules B and C are a first guess: their owners must confirm or
  replace them before those services enforce them.
- There are no scoped permissions yet (for example "only this parallel").
- Explicit denials are not modelled.
