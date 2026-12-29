const { EmbedBuilder, ActionRowBuilder } = require('discord.js');
const { SLUG, COLOR, UA, ROLES, CH } = require('./config');
const { loadState, saveState, cut, findChannel, findRole, linkButton, botLog } = require('./util');

const versionUrl = (v) => `https://modrinth.com/project/${SLUG}/version/${v.id}`;
const TYPE_COLOR = { release: 0x3fb950, beta: 0xf0a030, alpha: 0xf85149 };

async function fetchVersions() {
  const r = await fetch(`https://api.modrinth.com/v2/project/${SLUG}/version`, { headers: { 'User-Agent': UA } });
  if (!r.ok) throw new Error(`Modrinth HTTP ${r.status}`);
  const all = await r.json();
  return all
    .filter((v) => !v.status || v.status === 'listed')
    .sort((a, b) => new Date(b.date_published) - new Date(a.date_published));
}

function versionEmbed(v) {
  return new EmbedBuilder()
    .setColor(TYPE_COLOR[v.version_type] ?? COLOR)
    .setTitle(`Atomic Client ${v.version_number}`)
    .setURL(versionUrl(v))
    .setDescription(cut(v.changelog?.trim() || 'No changelog provided.', 3800))
    .addFields(
      { name: 'Minecraft', value: cut(v.game_versions.slice(-8).join(', '), 1000) || '–', inline: true },
      { name: 'Loader', value: v.loaders.join(', ') || '–', inline: true },
      { name: 'Type', value: v.version_type, inline: true },
    )
    .setTimestamp(new Date(v.date_published));
}

async function announce(client, v) {
  for (const g of client.guilds.cache.values()) {
    const ch = findChannel(g, CH.updates);
    if (!ch) continue;
    const role = findRole(g, ROLES.updates);
    await ch.send({
      content: role ? `${role}` : undefined,
      embeds: [versionEmbed(v)],
      components: [new ActionRowBuilder().addComponents(linkButton('View on Modrinth', versionUrl(v)))],
      allowedMentions: { roles: role ? [role.id] : [] },
    });
  }
}

async function check(client) {
  const state = loadState();
  const versions = await fetchVersions();
  if (!versions.length) return;
  if (!state.lastVersionId) { // erster Start: nichts nachposten
    state.lastVersionId = versions[0].id;
    return saveState(state);
  }
  const idx = versions.findIndex((v) => v.id === state.lastVersionId);
  const fresh = (idx === -1 ? [versions[0]] : versions.slice(0, idx)).reverse();
  for (const v of fresh) {
    await announce(client, v);
    state.lastVersionId = v.id;
    saveState(state);
  }
}

async function announceLatest(client) {
  const [v] = await fetchVersions();
  if (!v) throw new Error('Keine Version auf Modrinth gefunden.');
  await announce(client, v);
  return v;
}

function start(client) {
  let lastErr = '';
  const run = () => check(client).catch((e) => {
    console.error('Modrinth-Check:', e.message);
    if (e.message === lastErr) return; // shortcut: same error (e.g. 404 before the project is public) reported once
    lastErr = e.message;
    client.guilds.cache.forEach((g) => botLog(g, `Modrinth-Check fehlgeschlagen: ${e.message}`));
  });
  run();
  setInterval(run, Math.max(1, Number(process.env.POLL_MINUTES) || 5) * 60_000);
}

module.exports = { start, announceLatest, versionEmbed };
