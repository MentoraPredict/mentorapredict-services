// Shared Identity session parsing: both modules retain rotated tokens only in VU memory.
export function sessionState(body) {
  return {
    accessToken: body.accessToken,
    refreshToken: body.refreshToken,
    renewAt: Date.parse(body.expiresAt) - 60000,
    refreshExpiresAt: Date.parse(body.refreshExpiresAt) - 60000,
  };
}
