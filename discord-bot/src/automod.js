// Automod: deletes rule breaks, keeps strikes, times out or bans, and handles appeals by DM.
const fs = require('fs');
const path = require('path');
const {
  ChannelType, PermissionFlagsBits: P, PermissionsBitField, AttachmentBuilder, ActionRowBuilder, ButtonBuilder, ButtonStyle,
  MessageFlags, ModalBuilder, TextInputBuilder, TextInputStyle,
} = require('discord.js');
const { ROLES, TICKET_DOMAINS, OFFICIAL } = require('./config');
const { badHost, botLog, findChannel, findRole, cut } = require('./util');

const DATA = path.join(__dirname, '..', 'data');
const STRIKES_FILE = path.join(DATA, 'strikes.json');
const WINDOW = 14 * 24 * 3600e3; // strikes count for 14 days
const MIN = 60e3;
const COOLDOWN = 30e3; // one burst is one strike
const OWNER_CH = '🔒・owner-reports';
const INVITE_RE = /(discord\.gg|dsc\.gg|discord(?:app)?\.com\/invite)\/([A-Za-z0-9-]+)/gi;
const GIF_HOSTS = ['tenor.com', 'giphy.com'];
const BAD_FILE = /\.(jar|exe|msi|bat|cmd|scr|dll|ps1|vbs|apk|zip|rar|7z)$/i;
const STEPS = [
  { action: 'warn' },
  { action: 'timeout', ms: 10 * MIN, label: '10 minute timeout' },
  { action: 'timeout', ms: 60 * MIN, label: '1 hour timeout' },
  { action: 'timeout', ms: 24 * 60 * MIN, label: '24 hour timeout' },
  { action: 'ban', label: 'ban' },
];
const recent = new Map(); // userId -> [{t, c}] for the repeat check

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

function load() {
  let s;
  try { s = JSON.parse(fs.readFileSync(STRIKES_FILE, 'utf8')); } catch { s = {}; }
  return { users: {}, bans: [], appeals: {}, ...s };
}
function save(s) {
  fs.mkdirSync(DATA, { recursive: true });
  fs.writeFileSync(STRIKES_FILE, JSON.stringify(s, null, 2));
}
const active = (s, uid, now = Date.now()) => (s.users[uid] || []).filter((x) => now - x.t < WINDOW);

// Returns { hard, reason } for a rule break, or null. "hard" breaks can end in a ban, the others only in a short timeout.
function classify({ userId, content = '', files = [], mentions = 0, inTicket = false, repeat = true, now = Date.now() }) {
  for (const m of content.matchAll(INVITE_RE)) {
    if (!(m[1].toLowerCase() === 'dsc.gg' && m[2].toLowerCase() === 'atomic-client')) return { hard: true, reason: 'advertising another Discord server' };
  }
  if (mentions > 5) return { hard: true, reason: 'mass mention' };
  if (repeat) {
    const c = content.trim().toLowerCase();
    const list = (recent.get(userId) || []).filter((x) => now - x.t < 10e3);
    list.push({ t: now, c });
    recent.set(userId, list);
    if (c && list.filter((x) => x.c === c).length >= 4) return { hard: true, reason: 'spam (repeated message)' };
  }
  const host = badHost(content, [...GIF_HOSTS, ...(inTicket ? TICKET_DOMAINS : [])]);
  if (host) return { hard: false, reason: `link not allowed (${host})` };
  const file = !inTicket && files.find((a) => BAD_FILE.test(a.name || '') || a.size > 25 * 1024 * 1024);
  if (file) return { hard: false, reason: `file not allowed (${file.name})` };
  return null;
}

// Ladder position from all strikes and hard strikes. Only the 5th hard strike bans.
function stepFor(total, hard) {
  if (hard >= 5) return STEPS[4];
  const i = Math.min(total, 4) - 1;
  return STEPS[Math.max(0, hard ? i : Math.min(i, 2))];
}

const dmButton = (id, label, style) => [new ActionRowBuilder().addComponents(new ButtonBuilder().setCustomId(id).setLabel(label).setStyle(style))];

async function handle(m, { repeat = true } = {}) {
  const uid = m.author.id;
  const hit = classify({
    userId: uid, content: m.content || '', files: [...m.attachments.values()], mentions: m.mentions.users.size,
    inTicket: !!m.channel.topic?.startsWith('ticket:'), repeat,
  });
  if (!hit) return false;

  // Read and write the strike file before the first await, so parallel messages cannot overwrite each other.
  const now = Date.now();
  const s = load();
  const list = active(s, uid, now);
  if (list.length && now - list[list.length - 1].t < COOLDOWN) {
    await m.delete().catch(() => {});
    return true;
  }
  list.push({ t: now, hard: hit.hard, reason: hit.reason, channel: m.channel.name, msg: cut(m.content || '[attachment]', 300) });
  s.users[uid] = list;
  let step = stepFor(list.length, list.filter((x) => x.hard).length);
  // Circuit breaker: at most 3 automatic bans per hour, then 24 h timeouts.
  s.bans = s.bans.filter((t) => now - t < 60 * MIN);
  const breaker = step.action === 'ban' && s.bans.length >= 3;
  if (breaker) step = STEPS[3];
  if (step.action === 'ban') s.bans.push(now);
  save(s);

  await m.delete().catch(() => {});
  let applied = step.label || 'warning';
  if (step.action === 'warn') {
    const w = await m.channel.send(`${m.author}, your message was removed: ${hit.hard ? hit.reason : 'only official links and safe files are allowed'}. Please read the rules.`).catch(() => null);
    if (w) setTimeout(() => w.delete().catch(() => {}), 10e3);
  } else {
    // DM first: after a ban the bot can no longer reach the user.
    await m.author.send({
      content: `You got a **${step.label}** on **${m.guild.name}**.\nReason: ${hit.reason}\nIf this is wrong, press the button to appeal.`,
      components: dmButton(`appeal_start:${m.guild.id}`, 'Appeal', ButtonStyle.Primary),
    }).catch(() => {});
    const done = step.action === 'ban'
      ? m.guild.members.ban(uid, { reason: `Automod: ${hit.reason}`, deleteMessageSeconds: 0 })
      : (m.member ?? await m.guild.members.fetch(uid)).timeout(step.ms, `Automod: ${hit.reason}`);
    await done.catch((e) => { applied += ` FAILED (${e.message})`; });
  }

  if (breaker) applied += ' (ban held back, more than 3 bans this hour)';
  await botLog(m.guild, `Automod ${applied}: ${m.author.tag} in #${m.channel.name}: ${hit.reason} (strike ${list.length})`);
  if (step.action !== 'warn') await sendReport(m.guild, uid, m.author.tag, list, applied);
  return true;
}

function reportHtml(tag, uid, list, action) {
  const rows = list.map((x) => `<tr><td>${new Date(x.t).toISOString()}</td><td>${x.hard ? 'serious' : 'minor'}</td><td>${esc(x.reason)}</td><td>#${esc(x.channel)}</td><td><pre>${esc(x.msg)}</pre></td></tr>`).join('');
  return `<!doctype html><html><head><meta charset="utf-8"><title>Report ${esc(uid)}</title><style>
body{font-family:system-ui,sans-serif;background:#0d1117;color:#e6edf3;padding:24px}
h1{color:#00c8ff}table{border-collapse:collapse;width:100%}td,th{border-bottom:1px solid #30363d;padding:8px;text-align:left;vertical-align:top}
pre{white-space:pre-wrap;margin:0}
</style></head><body><h1>Atomic Client · Moderation report</h1>
<p><b>User ID:</b> ${esc(uid)}<br><b>Tag:</b> ${esc(tag)}<br><b>Latest action:</b> ${esc(action)}<br><b>Strikes (14 days):</b> ${list.length}</p>
<table><tr><th>Time (UTC)</th><th>Weight</th><th>Reason</th><th>Channel</th><th>Removed message</th></tr>${rows}</table></body></html>`;
}

// Owner-only channel: nobody but the Owner role (and admins) can see it.
async function ownerChannel(guild) {
  const found = findChannel(guild, OWNER_CH);
  if (found) return found;
  const owner = findRole(guild, ROLES.owner);
  return guild.channels.create({
    name: OWNER_CH,
    type: ChannelType.GuildText,
    permissionOverwrites: [
      { id: guild.roles.everyone.id, deny: [P.ViewChannel] },
      ...(owner ? [{ id: owner.id, allow: [P.ViewChannel, P.ReadMessageHistory, P.SendMessages, P.AttachFiles] }] : []),
    ],
  });
}

async function sendReport(guild, uid, tag, list, action, extra = {}) {
  const ch = await ownerChannel(guild).catch(() => null);
  if (!ch) return false;
  return ch.send({
    content: cut(extra.content || `📋 **${action}** for <@${uid}> (${tag}), ${list.length} strikes in 14 days`, 1900),
    components: extra.components || [],
    files: [new AttachmentBuilder(Buffer.from(reportHtml(tag, uid, list, action)), { name: `report-${uid}.html` })],
    allowedMentions: { parse: [] },
  }).then(() => true).catch(() => false);
}

// ---- Appeals. Timed-out and banned users cannot use the server, so everything runs in the bot's DM. ----

async function punishment(guild, uid) {
  if (await guild.bans.fetch({ user: uid, force: true }).catch(() => null)) return { banned: true };
  const member = await guild.members.fetch({ user: uid, force: true }).catch(() => null);
  if (member && member.communicationDisabledUntilTimestamp > Date.now()) return { member };
  return null;
}

async function appealStart(i) {
  const gid = i.customId.split(':')[1];
  return i.reply({
    content: 'When you send an appeal, a report is created for the server owner. It contains your user ID, your removed messages, the channels and the reasons of the last 14 days, and your text. Only the owner sees it.',
    components: dmButton(`appeal_accept:${gid}`, 'I accept, write appeal', ButtonStyle.Success),
  });
}

async function appealAccept(i) {
  const gid = i.customId.split(':')[1];
  return i.showModal(new ModalBuilder().setCustomId(`appeal_modal:${gid}`).setTitle('Appeal').addComponents(
    new ActionRowBuilder().addComponents(new TextInputBuilder().setCustomId('reason').setLabel('Why should it be removed?')
      .setStyle(TextInputStyle.Paragraph).setRequired(true).setMaxLength(800)),
  ));
}

async function appealSubmit(i) {
  await i.deferReply();
  const gid = i.customId.split(':')[1];
  const guild = await i.client.guilds.fetch(gid).catch(() => null);
  if (!guild) return i.editReply('Server not found.');
  const state = await punishment(guild, i.user.id);
  if (!state) return i.editReply('You have no active timeout or ban, so there is nothing to appeal.');
  if (load().appeals[i.user.id]) return i.editReply('Your appeal is already waiting for the owner.');
  const reason = i.fields.getTextInputValue('reason').trim();
  const action = state.banned ? 'ban appeal' : 'timeout appeal';
  const sent = await sendReport(guild, i.user.id, i.user.tag, active(load(), i.user.id), action, {
    content: `📨 **${action}** from <@${i.user.id}> (${i.user.tag})\n> ${cut(reason, 800).replace(/\n/g, '\n> ')}`,
    components: [new ActionRowBuilder().addComponents(
      new ButtonBuilder().setCustomId(`appeal_ok:${i.user.id}`).setLabel(state.banned ? 'Unban' : 'Remove timeout').setStyle(ButtonStyle.Success),
      new ButtonBuilder().setCustomId(`appeal_no:${i.user.id}`).setLabel('Reject').setStyle(ButtonStyle.Danger),
    )],
  });
  if (!sent) return i.editReply('The appeal could not be delivered. Please try again later.');
  const s = load();
  s.appeals[i.user.id] = Date.now();
  save(s);
  return i.editReply('Appeal sent. You get a message here when the owner has decided.');
}

async function appealDecide(i) {
  const [kind, uid] = i.customId.split(':');
  const isOwner = i.memberPermissions?.has(PermissionsBitField.Flags.Administrator) || i.member.roles.cache.some((r) => r.name === ROLES.owner);
  if (!isOwner) return i.reply({ content: 'Owner only.', flags: MessageFlags.Ephemeral });
  await i.deferReply();
  const accept = kind === 'appeal_ok';
  if (accept) {
    const state = await punishment(i.guild, uid);
    const fail = (e) => i.editReply(`Could not lift it: ${e.message}`);
    try {
      if (state?.banned) await i.guild.bans.remove(uid, `Appeal accepted by ${i.user.tag}`);
      else if (state) await state.member.timeout(null, `Appeal accepted by ${i.user.tag}`);
    } catch (e) { return fail(e); }
  }
  const s = load();
  delete s.appeals[uid];
  if (accept) delete s.users[uid]; // otherwise the next small mistake punishes harder again
  save(s);
  await i.message.edit({ components: [] }).catch(() => {});
  const user = await i.client.users.fetch(uid).catch(() => null);
  const told = await user?.send(accept
    ? `Your appeal was accepted. ${OFFICIAL.discord}`
    : 'Your appeal was rejected.').then(() => true).catch(() => false);
  return i.editReply(`${accept ? '✅ Accepted' : '❌ Rejected'} <@${uid}> by ${i.user}.${told ? '' : ' (Could not send them a DM.)'}`);
}

// Used by /unban, /untimeout and /strikes.
function clearStrikes(uid) {
  const s = load();
  delete s.users[uid];
  delete s.appeals[uid];
  save(s);
}
const strikesOf = (uid) => active(load(), uid);

module.exports = { handle, classify, stepFor, reportHtml, sendReport, appealStart, appealAccept, appealSubmit, appealDecide, clearStrikes, strikesOf };
