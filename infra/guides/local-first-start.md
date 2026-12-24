# Local: test before AWS

How to try the platform base of module A on your machine, in order, before using a laboratory. Each
step says what to run and what to expect. Commands are for PowerShell and start at the repository
root.

The "State" line of each step records what has actually been run. Update it when you run a step.

## Before you start

| Need | Note |
| --- | --- |
| Docker Desktop running | `docker version` must show a server version. |
| JDK 21 | Only for step 7. |
| Python 3.12 or later | Only for step 3. |
| A `.env` file | If you have none: `Copy-Item .env.example .env`, then set `KEYCLOAK_DB_PASSWORD` and `KEYCLOAK_ADMIN_PASSWORD`. Both apply only when the Keycloak database is new. Set also `IDN_FIRST_ADMINISTRATOR_PASSWORD`: 8 characters or more, without the user name in it. Never commit the file. |
| Memory | On a machine with about 8 GB, follow the order and stop what the next step does not need. |

The first start of an image downloads it, and building `identity-service` or `eureka-server`
downloads Gradle and the dependencies.

## Start everything, without checks

To have the whole base running without following the steps below. Build the image of
`identity-service` the first time and whenever its code or a library changed; skip that line
otherwise:

```powershell
docker compose build identity-service
$env:IDN_AUTHORIZATION_STATE_PUBLISH_ENABLED = "true"
docker compose --profile eureka --profile rabbitmq --profile keycloak --profile authorization-state up -d --wait identity-postgres kafka rabbitmq eureka-server keycloak identity-valkey identity-service
docker compose --profile eureka --profile rabbitmq --profile keycloak --profile authorization-state ps
```

`identity-service` can take a minute or two more to answer. To stop it all, see [Stop](#stop).

| What | Address |
| --- | --- |
| `identity-service` (Swagger UI) | <http://localhost:8081/swagger-ui.html> |
| Keycloak console, with the administrator of your `.env` | <http://localhost:8180> |
| RabbitMQ console, user and password `mentora` unless `.env` changes them | <http://localhost:15672> |
| Eureka dashboard | <http://localhost:8761> |
| Kafka | `localhost:9092` |
| PostgreSQL of `identity-service` | `localhost:5433` |
| Valkey of the authorization state | `localhost:6380` |

n8n is optional and not part of the command above:

```powershell
docker compose --profile n8n up -d n8n          # http://localhost:5678
```

State: not verified as a single command.

## Clients (frontend)

The web, the public site and the mobile application live in
[`mentorapredict-clients`](https://github.com/MentoraPredict/mentorapredict-clients), cloned next to
this repository. They need Node 24 and pnpm (`corepack enable`). Their own READMEs have the detail.
Start the back end first, as above.

Install the packages, from this repository. It downloads them:

```powershell
cd ..\Mentorapredict-clients
pnpm install
if (-not (Test-Path .env.local)) { Copy-Item .env.example .env.local }
cd ..\Mentorapredict-services
```

Sign in to the web with user `adminmentorapredict` and the password you put in
`IDN_FIRST_ADMINISTRATOR_PASSWORD`. The first sign-in asks for a new one. `identity-service` creates
that administrator when it starts, if no account has that name; if you added the variable later, run
the `up` command again.

Then start what you need, each in its own terminal, from `mentorapredict-clients`:

| Application | Command | Address |
| --- | --- | --- |
| Web | `pnpm --filter @mentorapredict/web dev` | <http://localhost:5173>, the only port Keycloak accepts |
| Public site | `pnpm site` | <http://localhost:4321> |
| Mobile | `pnpm --filter @mentorapredict/mobile start --port 8082` | QR code for Expo Go, with the phone on the same Wi-Fi network. The port is needed because Expo uses 8081 by default, which is the port of `identity-service` |

What does not work yet:

- Creating an account with an invitation from the web has not been verified locally: events are off
  in `compose.yml`.
- Direct permissions, support access and change of email are previews without a server contract.
- The mobile application does not talk to any server: it offers a test sign-in with invented data.

State: not verified.

## Sign in with Keycloak

Optional. It needs the stack of [Start everything](#start-everything-without-checks), or at least
`identity-postgres`, `keycloak` and `identity-service`, and the web running.

### 1. Copy the secret of the client

1. Open <http://localhost:8180> and sign in with `KEYCLOAK_ADMIN_USERNAME` and
   `KEYCLOAK_ADMIN_PASSWORD` of your `.env`.
2. Change the realm from `master` to `mentora` (**Manage realms**).
3. Go to **Clients**, **identity-service**, **Credentials** and copy the **Client Secret**. Never
   commit it or paste it in a chat or a task.

### 2. Give it to `identity-service`

From the web, signed in as an administrator, in **Métodos de acceso**, **Conexión con Keycloak**:

| Field | Value |
| --- | --- |
| Dirección interna | `http://keycloak:8080` |
| Dirección pública | `http://localhost:8180` |
| Realm | `mentora` |
| Identificador del cliente | `identity-service` |
| Secreto del cliente | The one you copied |

Select **Probar conexión** and then **Guardar configuración**. The internal address is not
`localhost`: inside Compose, Keycloak is reached by its service name.

Instead of the web you can set `IDN_KEYCLOAK_CLIENT_SECRET` in `.env` and run
`docker compose --profile keycloak up -d identity-service`. What is saved from the web takes
precedence.

### 3. Link an account

The secret only connects both services. To sign in, somebody needs a linked account:

1. In Keycloak, realm `mentora`, **Users**, **Add user**: user name, email, first and last name.
2. In that user, **Credentials**, **Set password**, with **Temporary** off.
3. In the web, **Enlazar con Keycloak** (section of users): choose the user, for example
   `adminmentorapredict`, search the account you created and link it.
4. Sign out and sign in with **Continuar con Keycloak**. The form with user name and password is
   the one of the local accounts that `identity-service` keeps.

State: the connection was saved from the web on 2026-12-08. Linking and signing in have not been
verified.

## Steps

### 1. Database, brokers and registry

```powershell
docker compose --profile eureka --profile rabbitmq up -d --wait identity-postgres kafka rabbitmq eureka-server
docker compose --profile eureka --profile rabbitmq ps
```

Expected: the four services `healthy`.

State: verified on 2026-12-04 with images already built or downloaded.

### 2. Check them

Kafka. It creates a topic, sends a message, reads it and deletes the topic:

```powershell
docker compose exec -T kafka sh -c "cd /opt/kafka/bin && ./kafka-topics.sh --bootstrap-server localhost:9092 --create --topic mp-smoke && echo hello | ./kafka-console-producer.sh --bootstrap-server localhost:9092 --topic mp-smoke && ./kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic mp-smoke --from-beginning --max-messages 1 --timeout-ms 30000; ./kafka-topics.sh --bootstrap-server localhost:9092 --delete --topic mp-smoke"
```

Expected: `hello` and `Processed a total of 1 messages`.

RabbitMQ:

```powershell
docker compose --profile rabbitmq exec rabbitmq rabbitmq-diagnostics -q check_running
(Invoke-WebRequest -UseBasicParsing http://localhost:15672).StatusCode
```

Expected: the node is running and `200`.

Eureka:

```powershell
(Invoke-RestMethod http://localhost:8761/actuator/health/readiness).status
```

Expected: `UP`. No service registers yet, so the dashboard on <http://localhost:8761> is empty.

PostgreSQL of `identity-service`:

```powershell
docker compose exec identity-postgres psql -U identity_local_admin -d identity -tAc "select rolname from pg_roles where rolname like 'idn%' order by 1"
```

Expected: `idn_app` and `idn_migrator`.

State: verified on 2026-12-04.

### 3. Keycloak and sign-in

Kafka, RabbitMQ and Eureka are not needed from here on:

```powershell
docker compose --profile eureka --profile rabbitmq stop eureka-server rabbitmq kafka
docker compose --profile keycloak up -d --wait keycloak
python -m unittest discover -s infra/local/keycloak-check -v
```

Expected: Keycloak `healthy` (the first start can take several minutes) and every test `ok`. The
check creates fictitious users and deletes them at the end.

State: Keycloak started and was `healthy` on 2026-12-04. The sign-in check has not been run for this
guide.

### 4. `identity-service` and the authorization state

Build the image again whenever the code of the service or of a library changed. Compose does not do
it by itself:

```powershell
docker compose build identity-service
$env:IDN_AUTHORIZATION_STATE_PUBLISH_ENABLED = "true"
docker compose --profile authorization-state --profile keycloak up -d --wait identity-valkey identity-service
```

The service has no health check in Compose: give it a minute or two before step 5.

State: not verified.

### 5. Check `identity-service`

```powershell
Invoke-RestMethod http://localhost:8081/actuator/health/readiness
Invoke-RestMethod http://localhost:8081/v1/login-methods
curl.exe -i -X POST http://localhost:8081/v1/accounts
```

Expected: status `UP`, an answer without error and `401` for the last one, which has no token. The
API can be browsed on <http://localhost:8081/swagger-ui.html>.

The service must publish in Valkey the identifier of its installation:

```powershell
docker compose exec identity-postgres psql -U identity_local_admin -d identity -tAc "select institution_id from idn.installation"
docker compose --profile authorization-state exec identity-valkey valkey-cli get mp:authz:v1:installation
```

Expected: the same identifier in both answers.

If something fails: `docker compose logs --tail 100 identity-service`.

State: not verified.

### 6. Emergency administrator

The emergency administrator signs in to `identity-service` without Keycloak or any other external
method. This step creates the first one. It needs the service of step 4 and an authenticator
application on a phone. It can be done only once per database, so keep the password and the entry of
the application.

Give the service a bootstrap secret, which only exists in this terminal:

```powershell
$bytes = New-Object byte[] 36
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:IDN_EMERGENCY_BOOTSTRAP_SECRET = [Convert]::ToBase64String($bytes)
docker compose --profile authorization-state --profile keycloak up -d identity-service
```

Wait until `Invoke-RestMethod http://localhost:8081/actuator/health/readiness` answers `UP`. Then
choose a password of 14 to 128 characters and start the activation:

```powershell
$password = [Net.NetworkCredential]::new("", (Read-Host "Password" -AsSecureString)).Password
$activation = @{ username = "rector"; password = $password; activationSecret = $env:IDN_EMERGENCY_BOOTSTRAP_SECRET } | ConvertTo-Json
(Invoke-RestMethod -Method Post -Uri http://localhost:8081/v1/emergency-activations -ContentType "application/json" -Body $activation).secret
```

Add the secret it prints to the authenticator application, as a time-based account. Confirm with the
code the application shows:

```powershell
$confirmation = @{ username = "rector"; password = $password; code = (Read-Host "Code") } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8081/v1/emergency-activations/confirmation -ContentType "application/json" -Body $confirmation
```

A code works only once: wait for the next one, sign in and use the token:

```powershell
$signIn = @{ username = "rector"; password = $password; code = (Read-Host "Next code") } | ConvertTo-Json
$session = Invoke-RestMethod -Method Post -Uri http://localhost:8081/v1/emergency-sessions -ContentType "application/json" -Body $signIn
Invoke-RestMethod http://localhost:8081/v1/roles -Headers @{ Authorization = "Bearer $($session.accessToken)" }
```

Expected: no answer to the confirmation, and the custom roles of the institution in the last
command, an empty list in a new database. The token lasts five minutes. Five failures in a row lock the account for fifteen minutes.

Finally take the bootstrap secret away and forget the password of the terminal:

```powershell
Remove-Item Env:IDN_EMERGENCY_BOOTSTRAP_SECRET
Remove-Variable password, activation, confirmation, signIn, session
docker compose --profile authorization-state --profile keycloak up -d identity-service
```

State: verified on 2026-12-04 on a throwaway database, with an invented password instead of typing it
and codes computed instead of read from a phone.

### 7. Automated tests

They start their own throwaway containers, so free the memory first:

```powershell
docker compose --profile eureka --profile rabbitmq --profile keycloak --profile authorization-state stop
.\gradlew.bat :services:identity-service:build :services:identity-service:integrationTest
.\gradlew.bat :services:eureka-server:build
```

Expected: `BUILD SUCCESSFUL` in each command.

If Gradle fails with `PKIX path building failed`, an antivirus that inspects HTTPS is signing the
connection with a certificate that Java does not trust. Run `.\gradlew.bat --stop` and repeat the
command adding `"-Djavax.net.ssl.trustStoreType=Windows-ROOT"`. TLS verification stays on.

State: the `identity-service` command was run on 2026-12-04, adding `--offline`, and passed. The
other one has not been run for this guide.

## Stop

Close the client applications with `Ctrl+C` in their terminals. If you started n8n, add
`--profile n8n` to the first command below.

```powershell
docker compose --profile eureka --profile rabbitmq --profile keycloak --profile authorization-state stop
Remove-Item Env:IDN_AUTHORIZATION_STATE_PUBLISH_ENABLED -ErrorAction SilentlyContinue
```

The data stays in the volumes. `down -v` instead of `stop` deletes it.

## What this does not test

| Not covered | Why |
| --- | --- |
| Account creation by hand | `compose.yml` does not pass the Keycloak and event settings it needs; see the [`identity-service` README](../../services/identity-service/README.md). |
| Other services accepting the tokens of `identity-service` | None of them is configured with its issuer yet. |
| API Gateway, ECS, network and Terraform on a real account | They need AWS: follow [QA: first start](qa-first-start.md). |
| Module C services | They have [their own local environment](../local/modulo-c/README.md), which needs much more memory. |
