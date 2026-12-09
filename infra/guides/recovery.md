# Production: recovery in us-west-2

How to rebuild production in `us-west-2` when `us-east-1` is not usable. It restores from backups:
there is no second environment running.

**Verification state:** **nothing here has been run in AWS.** The order of the deployment is covered
by offline tests. Whether the Learner Lab allows the backups, their copy and the replications is not
verified. The objectives of the first installation, 24 hours of data lost at most and 8 hours to
return, are met only once a rehearsal shows them (MPC-352).

## What the primary region keeps in us-west-2

Created by the [delivery of production](../../.github/DEPLOY.md#configure-production):

| What | How | Limit |
| --- | --- | --- |
| Databases of `identity-service`, Keycloak and `n8n` | AWS Backup, twice a day, copied to the vault `mp-prod-usw2-recovery` ([`68-backups`](../terraform/compositions/68-backups/README.md)) | What was written after the last copy is lost |
| Images | Replication of the registry | Only images published after the replication was created |
| Secrets, except the one of the authorizer | Replicas in Secrets Manager | Read only |

Kafka and RabbitMQ are not copied: their messages are lost. The cache is not copied:
`identity-service` writes its state again.

A [Reset of the laboratory](qa-first-start.md#after-a-reset-or-in-a-new-laboratory) removes the
copies too.

## Back up now

The first scheduled backup can take half a day. Before a rehearsal, make one and copy it. In
PowerShell, with the credentials of the laboratory:

```powershell
$account = aws sts get-caller-identity --query Account --output text
$role = "arn:aws:iam::${account}:role/LabRole"
$vault = "mp-prod-use1-backups"
$copy = "arn:aws:backup:us-west-2:${account}:backup-vault:mp-prod-usw2-recovery"
foreach ($database in "cluster:mp-prod-use1-idn-db", "cluster:mp-prod-use1-kc-db", "db:mp-prod-use1-n8n-db") {
  $job = aws backup start-backup-job --region us-east-1 --backup-vault-name $vault --resource-arn "arn:aws:rds:us-east-1:${account}:$database" --iam-role-arn $role --query BackupJobId --output text
  do {
    Start-Sleep -Seconds 30
    $state = aws backup describe-backup-job --region us-east-1 --backup-job-id $job --query State --output text
    "$database $state"
  } while ($state -in "CREATED", "PENDING", "RUNNING")
  $point = aws backup describe-backup-job --region us-east-1 --backup-job-id $job --query RecoveryPointArn --output text
  aws backup start-copy-job --region us-east-1 --source-backup-vault-name $vault --recovery-point-arn $point --destination-backup-vault-arn $copy --iam-role-arn $role --query CopyJobId --output text
}
```

Wait until the three copies are `COMPLETED`:

```powershell
aws backup list-recovery-points-by-backup-vault --region us-west-2 --backup-vault-name mp-prod-usw2-recovery --query "RecoveryPoints[].[ResourceArn,Status,CreationDate]" --output table
```

## Recover

1. Check out the commit that production was running: the images are chosen by the code.
2. Prepare the terminal as for any deployment from your machine
   ([variables](../../.github/scripts/deploy-environment.py), described at the top of the script),
   with these three:

```powershell
$env:ENTORNO = "prod"
$env:AWS_REGION = "us-west-2"
$env:RESTAURAR_RESPALDOS = "true"
```

3. Deploy:

```powershell
python .github\scripts\deploy-environment.py apply
```

It stops before creating anything if a secret or the copy of a database is missing, and prints the
date of each backup it restores. `FIRST_ADMINISTRATOR_PASSWORD` is not needed: the accounts and
their passwords are the restored ones.

4. Publish the web from `mentorapredict-clients` with the new public address, its path `/prod/web/`
   and the bucket `mentora-prod-web-<account>-us-west-2`.
5. Point the mobile application to the new public address. Without a domain (MPC-553) the address
   changes with the region.

## Check

- [ ] `GET <public address>/v1/login-methods` answers.
- [ ] The administrator signs in with the password it had.
- [ ] The accounts and the configuration of before are there.
- [ ] A sign-in with Keycloak returns to the web.
- [ ] The workflows of `n8n` open with their credentials.
- [ ] Write down the time of the failure, of the backups used and of the end.

## What may need a hand

| Symptom | What to do |
| --- | --- |
| The script says Keycloak was not updated | In its console, realm `mentora`, client `identity-service`: set *Valid redirect URIs* to `<public address>/v1/redirect-sign-ins/callback` |
| Keycloak fails after its connection had been saved from the web | In the web, restore the automatic connection: the saved one names the load balancer of `us-east-1` |
| A secret has to change | Make the replica independent first: `aws secretsmanager stop-replication-to-replica --region us-west-2 --secret-id <name>` |

## Afterwards

- The new environment backs up its databases, without a copy in another region.
- Returning to `us-east-1` is not automated.
- After a rehearsal, both regions keep charging until they are removed.
