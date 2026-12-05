# QA REST gateway (work in progress)

This composition prepares a regional REST API, the Lambda TOKEN authorizer of [`services/api-authorizer`](../../../../services/api-authorizer/README.md) and VPC Link v2 to an internal ALB. Every route needs the authorizer and its usage-plan key, except the ones listed in `public_routes`: by default `GET /v1/login-methods`, `GET /oauth2/jwks`, `POST /v1/emergency-sessions` and the sign-in with user name and password (`POST /v1/sessions`, `/v1/sessions/renewal` and `/v1/sessions/closure`). The two emergency activation routes are not published. Preflight answers allow credentials and the `X-Mentora-CSRF` header for the session cookie of the web, from `allowed_origin` only; the answers of the services themselves carry whatever CORS headers they add (`IDN_WEB_ORIGINS` in identity-service). The gateway maps the authorizer's `tenantId` context value to `X-Tenant-Id`, replaces that header on public routes, and answers 503 when the authorizer cannot decide. The authorizer cache is disabled so a cached authorization cannot bypass a Valkey failure. WebSocket and Keycloak login pages use their separate CloudFront VPC origin path and are not configured here.

This is not a complete or validated edge deployment. **Do not apply for real traffic yet**: WAF rules restricting the API to CloudFront, the CloudFront distribution, access logging and end-to-end tests are not implemented here. WAF and origin protection belong to MPC-550; the default execute-api endpoint is disabled until deliberately enabled. Test that a client-supplied `X-Tenant-Id` cannot override the authorizer value, and that the protected routes next to a public one still reach the authorizer. The root path `/` is not routed by `{proxy+}`.

## Before applying

- Network outputs, an internal ALB ARN and its security group, an HTTPS origin hostname and listener port with a matching certificate, and an allowed browser origin. All resources of the private integration must be in the same account.
- The package of the authorizer: `.\gradlew.bat :services:api-authorizer:build`, then `authorizer_package_path`.
- An existing IAM role for the function (`authorizer_role_arn`) that can run in a VPC, write its logs and read the secret. No role is created here.
- The Valkey of [`66-identity-data`](../66-identity-data/README.md) and its security group (`valkey_security_group_id`). `identity-service` must publish to it, and in QA `mp:authz:v1:institution:<tid>` is loaded by hand.
- An API Gateway API key for the installation, and a secret in Secrets Manager (`authorizer_secret_arn`) with a JSON object: `valkeyUrl` and `usageKey`, the value of that key. Create both outside Terraform and never put the values in variables or state.
- `trusted_issuers`: `identity-service`, and Keycloak only while its tokens are in use.

Use a distinct S3 backend key. Optional `usage_plans` define rate, burst and quota tiers; `api_key_plan_bindings` attaches the existing API key ID to its plan. Usage-plan throttling is best effort and does not replace authentication or application limits.

The integrations use `HTTP_PROXY` with VPC Link v2. The OPTIONS preflight and gateway errors include CORS headers for the configured origin; the backend must provide CORS headers on its own responses. Confirm backend path and `Host` behavior, CORS, TLS, tenant-header replacement, the 503 answer and the WAF restriction with real requests during MPC-548. Ensure that no other Terraform composition manages the same individual security group rules.
