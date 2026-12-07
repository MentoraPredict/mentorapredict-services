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

## Deployment

The [`70-edge`](../../infra/terraform/compositions/70-edge/README.md) composition
creates the function next to the gateway. It has not been deployed or tried end to
end yet.
