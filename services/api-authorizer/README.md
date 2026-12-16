# api-authorizer

The Lambda TOKEN authorizer of the API Gateway (MPC-549). It decides whether a
request with a token reaches a service, as the
[authorizer contract](../../libs/contracts/identity/authorizer-contract.md) says:
it verifies the token, reads the state that `identity-service` keeps in Valkey and
answers 401, 403, 503 or an allow policy with the institution and the usage key.

It is not one of the microservices of the platform. It lives under `services/` so
the pipeline checks it like them, but it uses no Spring and builds a ZIP for the
`java21` runtime of Lambda instead of an image. It follows the same four layers.

## Build and test

From the repository root; the integration tests need Docker:

```powershell
.\gradlew.bat :services:api-authorizer:build
.\gradlew.bat :services:api-authorizer:integrationTest
```

`build` leaves the package in `services/api-authorizer/build/lambda/api-authorizer.zip`.
The handler is `ec.edu.mentora.authz.interfaces.lambda.AuthorizerHandler::handle`.

## Configuration

| Variable | Value |
| --- | --- |
| `AUTHZ_TRUSTED_ISSUERS` | JSON object keyed by the exact `iss` value; each entry has `jwksUri` (HTTPS), `audience` and `maxLifetimeSeconds` (at most 300). |
| `AUTHZ_SECRET_ARN` | Secret in AWS Secrets Manager: a JSON object with `valkeyUrl` and `usageKey`. |

```json
{
  "https://identity.example.test": {
    "jwksUri": "https://identity.example.test/oauth2/jwks",
    "audience": "mentora-api",
    "maxLifetimeSeconds": 300
  }
}
```

The secret values never go into the repository, the environment of the function or
Terraform. While one of them is missing the authorizer answers 503.

## Timeouts and retries

Search the code for `Resilience (` to find where each one is applied.

| Call | Each attempt | Attempts | Worst case |
| --- | --- | --- | --- |
| Secrets Manager | 1 s to connect, 1.5 s for each read, 2 s in all | 2, the retry of the AWS SDK | 3 s, the limit of the whole call |
| Key set of an issuer | 1 s to connect, 1.5 s for the whole answer | 2, 100 ms apart | About 3.1 s |

Only no connection, no answer in time and a `5xx` are tried again (the SDK also
retries the throttling errors of AWS). Together they take about 6.1 s at most,
below the 10 s of the function and of the wait of the API Gateway.

Valkey keeps its own limits: 2 s to connect, 2 s for the command and one more try
with a new connection. In the worst case that alone is 8 s, so with a slow key
set or secret at the same time the gateway can give up first.

## Deployment

The [`70-edge`](../../infra/terraform/compositions/70-edge/README.md) composition
creates the function next to the gateway. It has not been deployed or tried end to
end yet.
