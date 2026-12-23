# Attendance service contract (v1)

`attendance-service` (ATT) has **no public REST API**. `classroom-service` (AUL) publishes the REST
facade described in `libs/contracts/openapi/classroom-service.yaml` and calls ATT over the internal
gRPC contract in this directory.

## Compatibility policy

- The Protobuf package version is part of the contract (`mentora.attendance.v1`). A breaking change
  requires a new major version directory and a new package, never an in-place edit.
- `buf lint` runs in the shared `estatico` CI job.
- `buf breaking --against` compares the pull request with its base branch. The baseline is a Git
  reference of this same repository: there is no parallel schema registry for Protobuf.
- Generated Java and gRPC stubs live in `:libs:contracts`; ATT and AUL depend on that module, so a
  single generated contract is shared by producer and consumer.

## Local checks

```bash
cd libs/contracts/proto/attendance-service/v1
buf lint
buf breaking --against "$(git rev-parse --show-toplevel)/.git#ref=origin/dev,subdir=libs/contracts/proto/attendance-service/v1"
```

The first version of the contract has no baseline to compare against; once it is on the base branch,
`buf breaking` rejects any incompatible change.

The pre-signed evidence upload and download grants cross the internal boundary as opaque URLs. The
service never moves evidence bytes.

## Authentication

The caller forwards the bearer token of the original request in the `authorization` gRPC metadata.
ATT validates the issuer, the signature and the audience, then derives the institution and the roles
from the token. A tenant header or request field is never trusted. ATT is deployed without a public
target group; only AUL reaches it.
