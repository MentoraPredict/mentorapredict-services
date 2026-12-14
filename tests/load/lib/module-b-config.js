// Pure configuration for Module B. Does not change Module A defaults.
export function moduleBConfig(env) {
  const profile = env.PROFILE || 'smoke';
  const target = env.TARGET_ENV || 'local';
  if (!['smoke', 'load'].includes(profile)) throw new Error('PROFILE must be smoke or load');
  if (!['local', 'qa', 'prod'].includes(target)) throw new Error('TARGET_ENV must be local, qa or prod');
  const base = env.PEO_URL || '';
  if (!/^https:\/\/[^/@?#]+(?::[0-9]+)?\/?$/i.test(base)) throw new Error('PEO_URL must be an HTTPS origin');
  for (const alias of ['A', 'B']) {
    const identity = env[`IDENTITY_URL_${alias}`] || '';
    if (!/^https:\/\/[^/@?#]+(?::[0-9]+)?\/?$/i.test(identity) &&
        !(target === 'local' && /^http:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?\/?$/i.test(identity))) {
      throw new Error(`IDENTITY_URL_${alias} must use HTTPS or local loopback HTTP`);
    }
    if (target === 'local' && !/^https?:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?\/?$/i.test(identity)) throw new Error('Local Identity must use loopback');
    if (!(env[`LOAD_USERNAME_${alias}`] || '') || !(env[`LOAD_PASSWORD_${alias}`] || '')) throw new Error(`Missing load credentials for ${alias}`);
    if (env[`LOAD_USERNAME_${alias}`].trim().toLowerCase() === 'rector') throw new Error('rector is not a load account');
  }
  const allowed = ['query', 'list', 'isolation', 'register', 'update'];
  const selected = (env.SCENARIOS || 'query,list,isolation').split(',').map((s) => s.trim()).filter(Boolean);
  if (!selected.length || new Set(selected).size !== selected.length || selected.some((s) => !allowed.includes(s))) throw new Error('Invalid SCENARIOS');
  const writes = selected.some((s) => ['register', 'update'].includes(s));
  if (target === 'prod' && (profile !== 'smoke' || writes)) throw new Error('Production permits smoke read-only only');
  if (writes && (!['local', 'qa'].includes(env.TARGET_ENV) || env.ALLOW_SYNTHETIC_WRITES !== 'yes')) throw new Error('Writes require explicit local or QA target and ALLOW_SYNTHETIC_WRITES=yes');
  if (writes && (env.WRITE_PEO_URL || '').replace(/\/$/, '') !== base.replace(/\/$/, '')) throw new Error('WRITE_PEO_URL must match the approved PEO_URL');
  if (writes && env.WRITE_JOURNAL_ACK !== 'yes') throw new Error('Writes require a private log sink and WRITE_JOURNAL_ACK=yes');
  if (target === 'local' && !/^https:\/\/(localhost|127\.0\.0\.1)(:[0-9]+)?\/?$/i.test(base)) throw new Error('Remote PEO requires TARGET_ENV=qa or prod');
  const total = profile === 'load' ? 50 : 5;
  const duration = profile === 'load' ? '5m' : '30s';
  const scenarios = {};
  selected.forEach((name, i) => {
    scenarios[name] = { executor: 'constant-vus', vus: Math.floor(total / selected.length) + (i < total % selected.length ? 1 : 0), duration, exec: name, gracefulStop: '10s' };
  });
  return { profile, target, base: base.replace(/\/$/, ''), selected, scenarios };
}

