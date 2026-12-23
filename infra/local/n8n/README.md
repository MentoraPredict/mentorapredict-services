# Draft: n8n flows (MPC-596)

## Invitation notice

[`idn-avisar-invitacion-telegram.json`](../../../gitops/n8n-flujos/idn-avisar-invitacion-telegram.json) sends an internal Telegram notice when identity-service
requests an account invitation. It does not send the invitation to the user.

```text
q.itg.avisar-invitacion -> RabbitMQ Trigger -> validate -> Telegram
```

- **Message:** the
  [internal invitation notice](../../../libs/contracts/identity/account-events-v1.md#internal-invitation-notice-rabbitmq):
  event ID, institution ID and time, without personal data.
- **Delivery:** the message is acknowledged when the execution succeeds. A send to Telegram that
  fails waits one minute in `q.itg.avisar-invitacion.retry.1m`, five times, and then goes to
  `q.itg.dlq`. A message that is not a valid notice goes to `q.itg.dlq` at once. A notice can be
  repeated; the flow does not remove duplicates.

## Local run

Telegram is simulated unless you load a real token.

```powershell
docker compose -f compose.yml -f infra/local/n8n/compose.flujo.yml --profile n8n --profile rabbitmq up -d rabbitmq n8n telegram-mock smtp-mock
python infra/local/n8n/flows.py import
```

[`flows.py`](flows.py) signs in to n8n through its web API, creates the credentials that are
missing and imports and publishes the flows. On a new n8n it also creates the owner and prints the
password once; set `N8N_OWNER_PASSWORD` to choose it, and to sign in later. The first start of n8n
on a new volume can take many minutes on a slow disk.

The user and password of the local RabbitMQ come from its container, where compose sets them; if the
shell has `RABBITMQ_USER` and `RABBITMQ_PASSWORD`, those are used.

The script never handles secrets. It creates `mentora-telegram` and `mentora-correo` empty: fill
them in the editor at `http://localhost:5678`.

| Credential | Simulator | Real |
| --- | --- | --- |
| `mentora-telegram` | token `local-test-token`, base URL `http://telegram-mock:8080` | token of BotFather |
| `mentora-correo` | host `smtp-mock`, port `1025`, any user and password, no SSL | `smtp.gmail.com`, port `465`, SSL, the account and an app password |

The flows name no chat and no sender: import fills in `TELEGRAM_CHAT_ID` and `MAIL_FROM`, and export
puts the placeholders back. With Gmail, `MAIL_FROM` is the account.

## Email flow

`itg-enviar-mensaje-correo` takes the place of integration-service until that service exists. It
reads `q.itg.enviar-mensaje` (DOC-ARQ-05), which only one consumer can own: a new kind of message is a
new branch of this flow. ADR-0021 keeps n8n for internal flows, so it has to record this exception.

No service publishes this message yet. It is JSON, and every field is required:

```json
{"tipo": "invitacion", "correo": "ana@example.org", "nombre": "Ana Paredes",
 "institucion": "Unidad Educativa Ejemplo", "enlace": "https://...", "vence": "2026-12-20T23:00:00Z"}
```

A message that is not valid goes to `q.itg.dlq`. A send that fails waits one minute in
`q.itg.enviar-mensaje.retry.1m`, five times, and then goes to `q.itg.dlq`. The three queues must
exist, as quorum queues: the script declares them in the local RabbitMQ only. Successful executions
are not saved, because the message holds personal data and the activation link.

The design is [`invitacion-cuenta.html`](../../../gitops/n8n-flujos/plantillas/invitacion-cuenta.html),
with `logo.png` attached inline. Change it there and import again: an edit made in the editor is not
taken back to the file. The simulator shows the last mail at `http://127.0.0.1:18083/last`.

## The n8n of AWS

First declare the queues on the broker. A flow whose queue is missing is not published, and
RabbitMQ publishes no management port in AWS, so the script runs its command line tool inside the
broker through Session Manager. It needs the AWS CLI with the credentials of the account:

```powershell
# 62-brokers: instance_ids.rabbitmq
python infra/local/n8n/flows.py queues <instance id>
```

Then open the tunnel of [`compositions/65-n8n`](../../terraform/compositions/65-n8n/README.md) and
point the script at it:

```powershell
$env:N8N_URL = "http://localhost:5679"
$env:RABBITMQ_HOST = "<host of rabbitmq_address of 62-brokers>"
$env:TELEGRAM_CHAT_ID = "<chat>"
$env:MAIL_FROM = "<sender>"
python infra/local/n8n/flows.py import
```

Type in `mentora-rabbitmq` the user and password of the secrets `rabbitmq/user` and
`rabbitmq/password` of the environment, and the token of the bot in `mentora-telegram`.

To check the whole path, publish the simulated notice and look for the message in the Telegram chat:

```powershell
python infra/local/n8n/flows.py try <instance id>
```

The queues are durable and of type quorum, and `queues` declares them with these arguments:

| Queue | Other arguments |
| --- | --- |
| `q.itg.avisar-invitacion`, `q.itg.enviar-mensaje` | None |
| `q.itg.avisar-invitacion.retry.1m`, `q.itg.enviar-mensaje.retry.1m` | `x-message-ttl` `60000`, `x-dead-letter-exchange` empty, `x-dead-letter-routing-key` the queue without `.retry.1m` |
| `q.itg.dlq` | `x-message-ttl` `1209600000` |

Not tried against AWS. The email flow cannot send from there: n8n has no access to port 465.

## What is kept

The owner, the flows and the credentials live in the `n8n-data` volume. They are kept when the
container is recreated and are lost when the volume is removed (`docker compose down -v`). After
that, the import restores the flows, and the secrets must be loaded again by hand.

## Try it

Publish the simulated notice of [`invitation-notice.json`](invitation-notice.json) through the
management API of RabbitMQ:

```powershell
$notice = Get-Content -Raw infra/local/n8n/invitation-notice.json
$login = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("mentora:mentora"))
$body = @{ properties = @{ delivery_mode = 2 }; routing_key = "q.itg.avisar-invitacion"
  payload = $notice.Trim(); payload_encoding = "string" } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:15672/api/exchanges/%2F/amq.default/publish" `
  -Headers @{ Authorization = "Basic $login" } -ContentType "application/json" -Body $body
```

It answers `routed : True`. The notice appears at `http://127.0.0.1:18082/messages`. The simulator
forgets its messages when it restarts, and it does not prove real Telegram delivery. While the
Telegram credential is empty, each send fails: the notice is retried five times and ends in
`q.itg.dlq`.

To try it from identity-service, start it with the same files. It queues a notice when an account is
created for a person registered in the institution; see its
[README](../../../services/identity-service/README.md).

```powershell
docker compose -f compose.yml -f infra/local/n8n/compose.flujo.yml --profile n8n --profile rabbitmq up -d --build identity-service
```

## QA

Not tried yet. The deployment turns the notices of identity-service on once `62-brokers` exists and
opens the way from n8n to RabbitMQ. The queues, the flows and the credentials are still loaded with
the steps above, and until then the notices wait in their queue. Do not store tokens, chat IDs or
personal data in Git or in the ticket.
