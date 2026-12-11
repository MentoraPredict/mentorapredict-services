# Keycloak of a deployed environment

The image that QA and production run on ECS (MPC-266). The local environment uses the public image
in development mode instead: see `compose.yml`.

| File | What it is |
| --- | --- |
| `Dockerfile` | Keycloak built for PostgreSQL, serving under `/auth` |
| `realm/mentora-realm.json` | The realm it creates on its first start |
| `test_realm.py` | Keeps that realm in step with the local one |

The realm differs from the local one on purpose:

- Only the client of `identity-service`, through which the web and the mobile applications sign in.
- No platform roles (`PLT_*`). With the secret of its client `identity-service` can manage users, but
  it cannot create a role, so nobody can be given one that does not exist.
- The first administrator, who must choose a password at the first sign-in. The second factor comes back with MPC-84.
- The secret, the return address and the administrator come from `MENTORA_*` variables.

Keycloak imports the realm only when it does not exist. Later changes are made in its console, which
is reached through the bastion and never through the gateway.

```bash
python -m unittest discover -s infra/keycloak -p "test_*.py"
docker build -t mentorapredict/keycloak:local infra/keycloak
```

The steps to deploy it are in [the first start of QA](../guides/qa-first-start.md).
