import { PROJECT } from '../shared/reports.js';

const FRESH = 60_000;
const BIGGEST = 1_000_000;

/** Keeps a copy of the confirmed scams from Supabase. When Supabase is slow or down, the last copy is used,
    so the site never waits long for it and never breaks because of it. */
export function confirmedList({ url = PROJECT.url, key = PROJECT.key, fresh = FRESH, wait = 4000 } = {}) {
  let list = null; // Until Supabase has answered once, the site does not mention sharing.
  let tried = -Infinity;
  let loading = null;

  async function load() {
    try {
      const response = await fetch(`${url}/rest/v1/rpc/kavach_scams`, { headers: { apikey: key }, redirect: 'error', signal: AbortSignal.timeout(wait) });
      const text = await response.text();
      if (!response.ok || text.length > BIGGEST) throw new Error(`answered ${response.status}`);
      list = Object.fromEntries(Object.entries(JSON.parse(text)).filter(([code, people]) => /^[0-9a-f]{64}$/.test(code) && Number.isInteger(people) && people > 0));
    } catch (error) {
      console.error('[kavach] shared reports:', error.message);
    }
  }

  return async () => {
    if (!loading && Date.now() - tried > fresh) {
      tried = Date.now();
      loading = load().finally(() => { loading = null; });
    }
    if (!list && loading) await loading; // Once there is a list, nobody waits.
    return list;
  };
}
