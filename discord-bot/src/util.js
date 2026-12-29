const fs = require('fs');
const path = require('path');
const { PermissionFlagsBits: P, ButtonBuilder, ButtonStyle, ChannelType } = require('discord.js');
const { STAFF_ROLES, CH, ALLOWED_DOMAINS } = require('./config');

const STATE_FILE = path.join(__dirname, '..', 'data', 'state.json');

function loadState() {
  try { return JSON.parse(fs.readFileSync(STATE_FILE, 'utf8')); } catch { return {}; }
}
function saveState(s) {
  fs.mkdirSync(path.dirname(STATE_FILE), { recursive: true });
  fs.writeFileSync(STATE_FILE, JSON.stringify(s, null, 2));
}

const cut = (s, n) => (s && s.length > n ? s.slice(0, n - 1) + '…' : s || '');

const isStaff = (member) =>
  !!member && (member.permissions.has(P.Administrator) ||
    member.roles.cache.some((r) => STAFF_ROLES.includes(r.name)));

const findChannel = (guild, name) =>
  guild.channels.cache.find((c) => c.name === name && c.type !== ChannelType.GuildCategory);

const findRole = (guild, name) => guild.roles.cache.find((r) => r.name === name);

async function botLog(guild, text) {
  const ch = findChannel(guild, CH.botLogs);
  if (ch) await ch.send(cut(text, 1900)).catch(() => {});
}

const linkButton = (label, url) => new ButtonBuilder().setLabel(label).setURL(url).setStyle(ButtonStyle.Link);

// Returns the first host that is not allowed, else null.
// shortcut: only finds http(s), www. and domains with common endings; exotic endings slip through.
const LINK_RE = /(?:https?:\/\/|www\.)[^\s<>()]+|\b(?:[a-z0-9-]+\.)+(?:com|net|org|io|gg|dev|app|xyz|live|me|co|de|ru|cc|to|ly|sh|link|click|download|info|site|online|top|pw|tk)\b[^\s<>()]*/gi;
function badHost(text, extra = []) {
  const allowed = [...ALLOWED_DOMAINS, ...extra];
  for (const m of text.match(LINK_RE) || []) {
    try {
      const host = new URL(/^https?:\/\//i.test(m) ? m : 'https://' + m).hostname.toLowerCase();
      if (!allowed.some((d) => host === d || host.endsWith('.' + d))) return host;
    } catch { return m; }
  }
  return null;
}

module.exports = { loadState, saveState, cut, isStaff, findChannel, findRole, botLog, linkButton, badHost };
