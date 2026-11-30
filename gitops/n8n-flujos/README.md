# n8n flows

Exported n8n workflows, one JSON file each. Never export credentials into this folder.

## Run n8n locally

```powershell
docker compose --profile n8n up -d n8n
```

Open `http://localhost:5678`. On a new `n8n-data` volume, create the owner account first. For AWS,
see [`compositions/65-n8n`](../../infra/terraform/compositions/65-n8n/README.md).

## Export after a change

```powershell
docker compose --profile n8n exec n8n n8n export:workflow --backup --output=/tmp/export/
docker compose --profile n8n cp n8n:/tmp/export/. gitops/n8n-flujos/
```

Each file is named after the workflow ID. The folder inside the container keeps the files of
earlier exports, including those of workflows deleted since then. Review `git diff` before
committing: an export can include data written by hand in a node, such as chat IDs or addresses.

## Restore

This folder is mounted read-only at `/workflows` in the local container.

```powershell
docker compose --profile n8n exec n8n n8n import:workflow --separate --input=/workflows
```

Importing replaces the workflow that has the same ID. Check each imported workflow, select its
credentials again if needed and publish it.
