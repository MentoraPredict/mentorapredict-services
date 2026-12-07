# QA data of identity-service

This composition creates the Valkey where `identity-service` keeps the state that the API Gateway authorizer reads, as the [authorizer contract](../../../../libs/contracts/identity/authorizer-contract.md) describes. It belongs only to `identity-service` and the authorizer: the other services use their own cache or a shared one, such as the one of [`80-modulo-c`](../80-modulo-c/README.md). It has not been applied yet. The database of `identity-service` is not created here.

The cache never evicts keys, is encrypted in transit and at rest, asks for a password and keeps no snapshots. It is a single `cache.t4g.micro` node in QA: while it is down, or empty after a restart until `identity-service` writes the state again, the authorizer rejects every request with a token.

Apply it after the network composition and before [`70-edge`](../70-edge/README.md), with a distinct S3 backend key:

- Inputs: `vpc_id`, `data_subnet_ids` and `client_security_group_ids`, the security group of the `identity-service` tasks once they exist.
- `valkey_security_group_id` goes to `70-edge`.
- The secret `valkey_secret_arn` holds the address with its password in the `url` key: give it to `identity-service` as `IDN_VALKEY_URL`, and copy it as `valkeyUrl` into the secret of the authorizer. The password is also kept in the Terraform state.

The whole state of the cache is written by `identity-service`, except `mp:authz:v1:institution:<tid>`, which in QA is loaded by hand.

One password gives read and write access. Separate users for the service and the authorizer, as the design of the platform expects, are not created yet.
