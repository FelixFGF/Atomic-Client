// Keeps the relay's beta flag in step with the Beta Tester role.
const { ROLES, RELAY_URL } = require('./config');
const { findRole, botLog, loadState, saveState } = require('./util');
const { linkedName } = require('./card');

const SYNC_MS = 30 * 60e3;
const LINK_POLL_MS = 15e3;
const LINK_POLL_MAX = 40; // 10 minutes
const watching = new Set();

// Same request as the beta accept in support.js. The secret is only sent in the header, never logged.
async function relayBeta(name, uid, on) {
  const secret = process.env.CREATOR_SECRET;
  if (!secret) throw new Error('CREATOR_SECRET not set');
  const body = on ? { name, discordId: uid } : { name, action: 'remove' };
  const r = await fetch(`${RELAY_URL}/api/beta`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${secret}`, 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  const t = (await r.text()).trim();
  if (r.status !== 200 || t !== 'ok') throw new Error(`relay answered ${r.status}`);
}

// Role on or off -> relay beta on or off for the linked name. A role holder without a link gets one DM.
async function syncMember(member, hasRole, deps) {
  const name = await deps.linkedName(member.id);
  if (!name) {
    if (hasRole && !deps.dmSent(member.id)) {
      deps.markDm(member.id);
      await deps.dm(member);
    }
    return 'not-linked';
  }
  deps.clearDm(member.id);
  await deps.relay(name, member.id, hasRole);
  return hasRole ? 'on' : 'off';
}

const stateDeps = {
  linkedName,
  relay: relayBeta,
  dmSent: (id) => !!loadState().betaNoLinkDm?.[id],
  markDm: (id) => { const s = loadState(); s.betaNoLinkDm = { ...s.betaNoLinkDm, [id]: true }; saveState(s); },
  clearDm: (id) => { const s = loadState(); if (s.betaNoLinkDm?.[id]) { delete s.betaNoLinkDm[id]; saveState(s); } },
  dm: (member) => member.send('You have the Beta Tester role, but your Minecraft account is not linked. Run /link in the Atomic Client server and enter the code in Atomic Client (Discord → Link account). Without the link the client does not let you in.').catch(() => {}),
};

async function syncRoleChange(member, hasRole) {
  try {
    return await syncMember(member, hasRole, stateDeps);
  } catch (e) {
    await botLog(member.guild, `Beta sync failed for <@${member.id}>: ${e.message}`);
  }
}

// /link: the link completes in the client, so poll until it does, then turn beta on.
function watchLink(member) {
  const role = findRole(member.guild, ROLES.beta);
  if (!role || !member.roles.cache.has(role.id) || watching.has(member.id)) return;
  watching.add(member.id);
  let tries = 0;
  const timer = setInterval(async () => {
    tries++;
    const name = await linkedName(member.id).catch(() => null);
    if (name || tries >= LINK_POLL_MAX) {
      clearInterval(timer);
      watching.delete(member.id);
      if (name) await syncRoleChange(member, true);
    }
  }, LINK_POLL_MS);
}

// Every role holder, at start and every 30 minutes.
async function syncAll(guild) {
  const role = findRole(guild, ROLES.beta);
  if (!role) return;
  await guild.members.fetch().catch(() => {});
  for (const m of role.members.values()) await syncRoleChange(m, true);
}

function start(client) {
  const all = () => client.guilds.cache.forEach((g) => syncAll(g).catch(() => {}));
  setTimeout(all, 60e3);
  setInterval(all, SYNC_MS);
}

// Plain checks for the core rule, with fake deps.
async function selfTest() {
  const assert = require('assert');
  const calls = [];
  const dms = new Set();
  let linked = null;
  const deps = {
    linkedName: async () => linked,
    relay: async (n, u, on) => calls.push(['relay', n, on]),
    dmSent: (id) => dms.has(id),
    markDm: (id) => dms.add(id),
    clearDm: (id) => dms.delete(id),
    dm: async () => calls.push(['dm']),
  };
  const m = { id: '1' };
  linked = 'Steve'; await syncMember(m, true, deps);   // role added, linked
  await syncMember(m, false, deps);                      // role removed, linked
  linked = null; await syncMember(m, true, deps);        // role, no link: DM
  await syncMember(m, true, deps);                       // still no link: no second DM
  linked = 'Steve'; await syncMember(m, true, deps);     // link after role
  assert.deepStrictEqual(calls, [['relay', 'Steve', true], ['relay', 'Steve', false], ['dm'], ['relay', 'Steve', true]]);
}

module.exports = { syncMember, syncRoleChange, watchLink, syncAll, start, selfTest };
