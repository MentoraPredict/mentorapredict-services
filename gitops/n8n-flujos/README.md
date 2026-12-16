# n8n flows

Exported n8n workflows, one JSON file each. Never export credentials into this folder.

A flow is named `<service>-<action>-<channel>`, in lowercase, with the three letters of the service
that owns the event or command, such as `idn-avisar-invitacion-telegram`. The file has the same name.
Credentials are named `mentora-<system>`, and the flows refer to them by name. Email designs live in
[`plantillas`](plantillas).

## Run n8n locally

```powershell
docker compose --profile n8n up -d n8n
```

Open `http://localhost:5678`. On a new `n8n-data` volume, create the owner account first. For AWS,
see [`compositions/65-n8n`](../../infra/terraform/compositions/65-n8n/README.md).

## Export after a change

```powershell
python infra/local/n8n/flows.py export
```

The script keeps only the definition of each flow, without owner, dates or IDs, and puts the
placeholder of the Telegram chat back. It skips the flows whose name does not follow the rule.
Review `git diff` before committing: a flow can include data written by hand in a node, such as
addresses.

## Restore

```powershell
python infra/local/n8n/flows.py import
```

Importing replaces the flow that has the same name. Credentials are not part of the flows. For the
n8n of AWS see [`infra/local/n8n`](../../infra/local/n8n/README.md).
