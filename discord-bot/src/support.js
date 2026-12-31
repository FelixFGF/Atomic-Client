const {
  ChannelType, PermissionFlagsBits: P, EmbedBuilder, ActionRowBuilder, ButtonBuilder, ButtonStyle,
  ModalBuilder, TextInputBuilder, TextInputStyle, AttachmentBuilder, MessageFlags,
} = require('discord.js');
const { ROLES, STAFF_ROLES, CAT, CH, COLOR, TICKET_TYPES, TICKET_CAT, CREATOR_COLOR, RELAY_URL, UA, BETA_COLOR } = require('./config');
const { cut, isStaff, findChannel, findRole, botLog } = require('./util');
const { linkedName } = require('./card');
const { latest, setLatest } = require('./beta');

const eph = (content) => ({ content, flags: MessageFlags.Ephemeral });
const TICKET_PERMS = [P.ViewChannel, P.ReadMessageHistory, P.SendMessages, P.AttachFiles, P.EmbedLinks];

// Step 1: button -> form
function showTicketForm(i) {
  const type = i.customId.split(':')[1];
  const T = TICKET_TYPES[type];
  if (!T) return i.reply(eph('Unknown ticket type.'));
  if (type === 'legal') return showLegalForm(i);
  const old = i.guild.channels.cache.find((c) => c.topic?.startsWith(`ticket:${i.user.id}:`));
  if (old) return i.reply(eph(`You already have an open ticket: ${old}`));

  const f = (id, label, style, required, placeholder) =>
    new ActionRowBuilder().addComponents(
      new TextInputBuilder().setCustomId(id).setLabel(label).setStyle(style).setRequired(required)
        .setMaxLength(style === TextInputStyle.Short ? 200 : 1000).setPlaceholder(placeholder || ''),
    );
  return i.showModal(new ModalBuilder().setCustomId(`ticket_modal:${type}`).setTitle(cut(T.label, 45)).addComponents(
    f('summary', 'Short summary', TextInputStyle.Short, true),
    f('env', 'Atomic / Minecraft version and loader', TextInputStyle.Short, true, 'e.g. 1.0.0 / 1.21.x / loader name'),
    f('details', 'What happened?', TextInputStyle.Paragraph, true),
    f('steps', 'Steps to reproduce (if known)', TextInputStyle.Paragraph, false),
    f('log', 'Crash log link (optional)', TextInputStyle.Short, false, 'e.g. a mclo.gs link'),
  ));
}

const ticketRow = (claim) => new ActionRowBuilder().addComponents(
  ...(claim ? [new ButtonBuilder().setCustomId('ticket_claim').setLabel('🙋 Claim').setStyle(ButtonStyle.Secondary)] : []),
  new ButtonBuilder().setCustomId('ticket_close').setLabel('🔒 Close').setStyle(ButtonStyle.Danger),
);

// One category per ticket type. Only staff see it; creator category is for Developer only.
async function ticketCategory(g, key) {
  const name = TICKET_CAT[key] || CAT.tickets;
  const found = g.channels.cache.find((c) => c.type === ChannelType.GuildCategory && c.name === name);
  if (found) return found;
  const roles = (key === 'creator' ? [ROLES.dev] : key === 'legal' ? [ROLES.owner] : STAFF_ROLES).map((n) => findRole(g, n)).filter(Boolean);
  return g.channels.create({
    name,
    type: ChannelType.GuildCategory,
    ...(key === 'creator' ? { position: 0 } : {}),
    permissionOverwrites: [
      { id: g.roles.everyone.id, deny: [P.ViewChannel] },
      ...roles.map((r) => ({ id: r.id, allow: [P.ViewChannel, P.ReadMessageHistory] })),
    ],
  });
}

// Step 2: form -> private channel. Legal claims have their own form and are visible to the Owner only.
const LEGAL_NOTE = 'Proof of ownership is required. Verified claims are acted on without delay: the content is removed or changed.';

function showLegalForm(i) {
  const old = i.guild.channels.cache.find((c) => c.topic?.startsWith(`ticket:${i.user.id}:`));
  if (old) return i.reply(eph(`You already have an open ticket: ${old}`));
  return i.showModal(new ModalBuilder().setCustomId('ticket_modal:legal').setTitle('Legal / ownership claim').addComponents(
    field('who', 'Your name or company, and contact', TextInputStyle.Short, 'Name, email or Discord'),
    field('what', 'Which content (link, message link or file)', TextInputStyle.Paragraph, 'Link to the content on Atomic Client, Discord or elsewhere'),
    field('proof', 'Proof that it is yours', TextInputStyle.Paragraph, 'Link to your original, registration, or where you published it first'),
    field('reason', 'Reason for the claim', TextInputStyle.Short, 'copyright, trademark, personal data or other'),
  ));
}

async function createTicket(i) {
  const type = i.customId.split(':')[1];
  const T = TICKET_TYPES[type];
  const g = i.guild;
  const get = (k) => i.fields.getTextInputValue(k);
  const legal = type === 'legal';
  const staff = (legal ? [ROLES.owner] : STAFF_ROLES).map((n) => findRole(g, n)).filter(Boolean);
  const pingRole = findRole(g, ROLES[T.ping]);
  const parent = await ticketCategory(g, type);

  const ch = await g.channels.create({
    name: `${type}-${i.user.username}`.slice(0, 90),
    topic: `ticket:${i.user.id}:${type}`,
    parent: parent?.id,
    permissionOverwrites: [
      { id: g.roles.everyone.id, deny: [P.ViewChannel] },
      { id: i.user.id, allow: TICKET_PERMS },
      ...staff.map((r) => ({ id: r.id, allow: TICKET_PERMS })),
    ],
  });
  const fields = legal ? [
    { name: 'Claimant', value: cut(get('who'), 1000) },
    { name: 'Content', value: cut(get('what'), 1000) },
    { name: 'Proof of ownership', value: cut(get('proof'), 1000) },
    { name: 'Reason', value: cut(get('reason'), 1000) },
  ] : [
    { name: 'Versions', value: cut(get('env'), 1000) },
    { name: 'What happened?', value: cut(get('details'), 1000) },
    { name: 'Steps to reproduce', value: cut(get('steps'), 1000) || '–' },
    { name: 'Crash log', value: cut(get('log'), 1000) || '–' },
  ];
  const emb = new EmbedBuilder().setColor(legal ? CREATOR_COLOR : COLOR).setTitle(`${T.emoji} ${T.label}: ${cut(legal ? 'Ownership claim' : get('summary'), 200)}`)
    .addFields(...fields).setFooter({ text: T.hint });
  if (legal) emb.setDescription(LEGAL_NOTE);
  await ch.send({
    content: `${i.user} ${pingRole ?? ''}`.trim(),
    embeds: [emb],
    components: [ticketRow(true)],
    allowedMentions: { users: [i.user.id], roles: pingRole ? [pingRole.id] : [] },
  });
  const logCh = findChannel(g, CH.ticketLogs);
  if (logCh) await logCh.send(`${T.emoji} New **${T.label}** ticket ${ch} by ${i.user.tag}`).catch(() => {});
  if (legal) {
    const p = legalPriority({ what: get('what'), proof: get('proof'), reason: get('reason') });
    const text = `Legal claim ticket opened: ${ch.url}\nPriority: ${p}\nThe bot cannot verify ownership. Check the proof before acting.`;
    await g.members.fetch().catch(() => {});
    for (const m of findRole(g, ROLES.owner)?.members.values() ?? []) await m.send(text).catch(() => {});
  }
  return i.reply(eph(`Ticket created: ${ch}`));
}

function claimTicket(i) {
  if (!isStaff(i.member)) return i.reply(eph('Staff only.'));
  i.channel.send(`🙋 ${i.user} claimed this ticket.`).catch(() => {});
  return i.update({ components: [ticketRow(false)] });
}

async function closeTicket(i) {
  const ch = i.channel;
  if (!ch.topic?.startsWith('ticket:')) return i.reply(eph('This is not a ticket.'));
  if (!isStaff(i.member) && ch.topic.split(':')[1] !== i.user.id) return i.reply(eph('Only the ticket owner or staff can close this.'));
  await i.reply('This ticket will be closed in 5 seconds.');

  // shortcut: transcript holds the last 100 messages only, add paging for longer tickets.
  const msgs = [...(await ch.messages.fetch({ limit: 100 })).values()].reverse();
  const text = msgs.map((m) => `[${m.createdAt.toISOString()}] ${m.author.tag}: ${m.content}${m.attachments.size ? ' [attachment]' : ''}`).join('\n');
  const logCh = findChannel(i.guild, CH.ticketLogs);
  if (logCh) {
    await logCh.send({
      content: `Ticket \`${ch.name}\` closed by ${i.user}.`,
      files: [new AttachmentBuilder(Buffer.from(text || '(empty)'), { name: `${ch.name}.txt` })],
    });
  }
  setTimeout(() => ch.delete().catch(() => {}), 5000);
}

// ---- Creator programme ----

const isDeveloper = (member) => !!member && member.roles.cache.some((r) => r.name === ROLES.dev);
const NAME_RE = /^[A-Za-z0-9_]{2,16}$/;
const TIKTOK_RE = /^[A-Za-z0-9._]{2,24}$/;
// Long form (with or without www) with @handle, or the vm.tiktok.com short link (owner is read from its redirect).
const CLIP_RE = /^https:\/\/((www\.)?tiktok\.com\/@[A-Za-z0-9._]{2,24}\/video\/\d+|vm\.tiktok\.com\/[A-Za-z0-9]+\/?)(\?\S*)?$/;

// Minecraft name must exist. Returns the canonical name from Mojang, or null.
async function mcCanonical(name) {
  const r = await fetch(`https://api.mojang.com/users/profiles/minecraft/${encodeURIComponent(name)}`, { headers: { 'User-Agent': UA } });
  if (r.status === 204 || r.status === 404) return null;
  if (!r.ok) throw new Error(`Mojang HTTP ${r.status}`);
  return (await r.json()).name;
}

// TikTok handle (without @) that owns the clip, or null if it cannot be read.
async function clipOwner(clip) {
  const m = clip.match(/tiktok\.com\/@([A-Za-z0-9._]{2,24})\/video\//);
  if (m) return m[1];
  const r = await fetch(clip, { method: 'HEAD', redirect: 'manual', headers: { 'User-Agent': UA } });
  const loc = r.headers.get('location') || '';
  return loc.match(/tiktok\.com\/@([A-Za-z0-9._]{2,24})\/video\//)?.[1] ?? null;
}

// Format check only. A human checks followers and views.

// Format check only. A human checks followers and views.
function validateCreatorForm({ name, tiktok, clip }) {
  if (!NAME_RE.test(name)) return 'Minecraft name must be 2 to 16 characters: letters, digits or underscore.';
  if (!tiktok.startsWith('@') || !TIKTOK_RE.test(tiktok.slice(1))) return 'TikTok account must look like @Name.';
  if (!CLIP_RE.test(clip)) return 'Clip link must start with https://www.tiktok.com/ or https://vm.tiktok.com/.';
  return null;
}

function showCreatorForm(i) {
  const old = i.guild.channels.cache.find((c) => c.topic?.startsWith(`ticket:${i.user.id}:`));
  if (old) return i.reply(eph(`You already have an open ticket: ${old}`));
  const f = (id, label, style, placeholder, required = true) =>
    new ActionRowBuilder().addComponents(
      new TextInputBuilder().setCustomId(id).setLabel(label).setStyle(style).setRequired(required)
        .setMaxLength(style === TextInputStyle.Short ? 200 : 1000).setPlaceholder(placeholder || ''),
    );
  return i.showModal(new ModalBuilder().setCustomId('creator_modal').setTitle('Apply as creator').addComponents(
    f('mcName', 'Minecraft name (exactly as in game)', TextInputStyle.Short, 'e.g. Steve_99'),
    f('tiktok', 'TikTok account', TextInputStyle.Short, '@YourName'),
    f('clip', 'Link to your clip', TextInputStyle.Short, 'https://www.tiktok.com/@YourName/video/...'),
    f('cape', 'Cape idea (optional)', TextInputStyle.Paragraph, 'Optional. Image link or short description. Leave empty if none.', false),
    f('other', 'Anything else (optional)', TextInputStyle.Paragraph, 'Optional. Leave empty if none.', false),
  ));
}

async function createCreatorTicket(i) {
  const g = i.guild;
  const get = (k) => i.fields.getTextInputValue(k).trim();
  const form = { name: get('mcName'), tiktok: get('tiktok'), clip: get('clip') };
  const err = validateCreatorForm(form);
  if (err) return i.reply(eph(err));
  await i.deferReply({ flags: MessageFlags.Ephemeral });
  try {
    const mc = await mcCanonical(form.name);
    if (!mc) return i.editReply(`The Minecraft name **${form.name}** does not exist (checked with Mojang).`);
    form.name = mc;
    const owner = await clipOwner(form.clip);
    if (!owner) return i.editReply('Could not read the TikTok account from the clip link. Use the full link from the TikTok app.');
    if (owner.toLowerCase() !== form.tiktok.slice(1).toLowerCase()) {
      return i.editReply(`This clip belongs to **@${owner}**, not to ${form.tiktok}.`);
    }
  } catch (e) {
    return i.editReply(`Check failed, try again later: ${e.message}`);
  }

  const dev = findRole(g, ROLES.dev);
  const parent = await ticketCategory(g, 'creator');
  const handle = form.tiktok.slice(1);
  // Topic holds the data the Accept button needs. Only safe characters get here (checked above).
  const ch = await g.channels.create({
    name: `creator-${i.user.username}`.slice(0, 90),
    topic: `ticket:${i.user.id}:creator:${form.name}:${handle}`,
    parent: parent?.id,
    permissionOverwrites: [
      { id: g.roles.everyone.id, deny: [P.ViewChannel] },
      { id: i.user.id, allow: TICKET_PERMS },
      ...(dev ? [{ id: dev.id, allow: TICKET_PERMS }] : []),
    ],
  });
  await ch.send({
    content: `${i.user}${dev ? ` ${dev}` : ''}`,
    embeds: [new EmbedBuilder().setColor(CREATOR_COLOR).setTitle('🌟 Creator application')
      .addFields(
        { name: 'Minecraft name', value: form.name, inline: true },
        { name: 'TikTok', value: `@${handle}`, inline: true },
        { name: 'Clip', value: cut(form.clip, 1000) },
        { name: 'Cape idea (optional)', value: cut(get('cape'), 1000) || '—' },
        { name: 'Anything else (optional)', value: cut(get('other'), 1000) || '—' },
      )],
    components: [new ActionRowBuilder().addComponents(
      new ButtonBuilder().setCustomId('creator_accept').setLabel('✅ Accept').setStyle(ButtonStyle.Success),
      new ButtonBuilder().setCustomId('creator_decline').setLabel('❌ Decline').setStyle(ButtonStyle.Danger),
      new ButtonBuilder().setCustomId('ticket_close').setLabel('🔒 Close').setStyle(ButtonStyle.Secondary),
    )],
    allowedMentions: { users: [i.user.id], roles: dev ? [dev.id] : [] },
  });
  return i.editReply(`Application sent: ${ch}`);
}

// Creates the Creator role if /setup never made it. Used on startup and on Accept.
async function ensureCreatorRole(g) {
  return findRole(g, ROLES.creator) ?? g.roles.create({
    name: ROLES.creator, color: CREATOR_COLOR, hoist: true, reason: 'Atomic Client creator programme',
  });
}

async function creatorAccept(i) {
  if (!isDeveloper(i.member)) return i.reply(eph('Developer only.'));
  const parts = i.channel.topic?.split(':') || [];
  if (parts[2] !== 'creator') return i.reply(eph('This is not a creator ticket.'));
  const [, uid, , mcName, tiktok] = parts;
  await i.deferReply({ flags: MessageFlags.Ephemeral });

  const role = await ensureCreatorRole(i.guild);
  const secret = process.env.CREATOR_SECRET;
  if (!secret) return i.editReply('CREATOR_SECRET is not set on the bot. Nothing was changed.');
  const member = await i.guild.members.fetch(uid).catch(() => null);
  if (!member) return i.editReply('Applicant is no longer on the server.');

  await member.roles.add(role);
  let res;
  try {
    res = await fetch(`${RELAY_URL}/api/creator`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${secret}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: mcName, tiktok }),
    });
  } catch (e) {
    await member.roles.remove(role).catch(() => {});
    return i.editReply(`Relay not reachable, role rolled back: ${e.message}`);
  }
  const text = (await res.text()).trim();
  if (res.status !== 200 || text !== 'ok') {
    await member.roles.remove(role).catch(() => {});
    const why = res.status === 401 ? 'secret is wrong (401)' : text === 'not allowed' ? 'player already has another rank' : cut(text, 300);
    return i.editReply(`Relay refused (${res.status}): ${why}. Role rolled back.`);
  }
  await i.channel.send('Accepted. Your rank is set. Your creator cape follows as soon as the image is ready.');
  return i.editReply('Accepted. Rank set via relay. Close the ticket after the cape is delivered.');
}

function showDeclineForm(i) {
  if (!isDeveloper(i.member)) return i.reply(eph('Developer only.'));
  return i.showModal(new ModalBuilder().setCustomId('creator_decline_modal').setTitle('Decline application').addComponents(
    new ActionRowBuilder().addComponents(
      new TextInputBuilder().setCustomId('reason').setLabel('Reason (posted in the ticket)')
        .setStyle(TextInputStyle.Paragraph).setRequired(true).setMaxLength(500),
    ),
  ));
}

async function declineCreator(i) {
  if (!isDeveloper(i.member)) return i.reply(eph('Developer only.'));
  const reason = i.fields.getTextInputValue('reason').trim();
  await i.channel.send(`❌ Declined. Reason: ${reason}`);
  return i.reply(eph('Declined and posted in the ticket.'));
}

// ---- Beta programme ----

const field = (id, label, style, placeholder, required = true) =>
  new ActionRowBuilder().addComponents(
    new TextInputBuilder().setCustomId(id).setLabel(label).setStyle(style).setRequired(required)
      .setMaxLength(style === TextInputStyle.Short ? 200 : 1000).setPlaceholder(placeholder || ''),
  );

const NOT_LINKED = 'Not linked yet. Ask them to run **/link** here and enter the code in Atomic Client, then press Accept again.';

// Only linked accounts can apply, so the Minecraft name comes from the link and is never typed by hand.
async function showBetaForm(i) {
  const role = findRole(i.guild, ROLES.beta);
  if (role && i.member.roles.cache.has(role.id)) return i.reply(eph('You are already a Beta Tester.'));
  const old = i.guild.channels.cache.find((c) => c.topic?.startsWith(`ticket:${i.user.id}:`));
  if (old) return i.reply(eph(`You already have an open ticket: ${old}`));
  const P_ = TextInputStyle.Paragraph, S_ = TextInputStyle.Short;
  return i.showModal(new ModalBuilder().setCustomId('beta_modal').setTitle('Apply for the beta').addComponents(
    field('reason', 'Why do you want to test Atomic Client?', P_, 'A few honest sentences.'),
    field('focus', 'What do you want to test? (optional)', P_, 'Optional. Performance, UI, cosmetics, multiplayer ...', false),
    field('idea', 'Feature recommendation (optional)', P_, 'Optional. Anything you would add or change.', false),
    field('setup', 'Your setup (optional)', S_, 'Optional. OS, RAM, Minecraft version, other clients', false),
  ));
}

async function createBetaTicket(i) {
  const g = i.guild;
  const get = (k) => i.fields.getTextInputValue(k).trim();
  await i.deferReply({ flags: MessageFlags.Ephemeral });
  const mc = await linkedName(i.user.id).catch(() => null);

  const staff = STAFF_ROLES.map((n) => findRole(g, n)).filter(Boolean);
  const dev = findRole(g, ROLES.dev);
  const parent = await ticketCategory(g, 'beta');
  const ch = await g.channels.create({
    name: `beta-${i.user.username}`.slice(0, 90),
    topic: `ticket:${i.user.id}:beta:${mc ?? ''}`,
    parent: parent?.id,
    permissionOverwrites: [
      { id: g.roles.everyone.id, deny: [P.ViewChannel] },
      { id: i.user.id, allow: TICKET_PERMS },
      ...staff.map((r) => ({ id: r.id, allow: TICKET_PERMS })),
    ],
  });
  await ch.send({
    content: `${i.user}${dev ? ` ${dev}` : ''}`,
    embeds: [new EmbedBuilder().setColor(COLOR).setTitle('🧪 Beta application')
      .addFields(
        { name: 'Minecraft name', value: mc ?? 'not linked yet', inline: true },
        { name: 'Why test?', value: cut(get('reason'), 1000) },
        { name: 'What to test (optional)', value: cut(get('focus'), 1000) || '—' },
        { name: 'Feature recommendation (optional)', value: cut(get('idea'), 1000) || '—' },
        { name: 'Setup (optional)', value: cut(get('setup'), 1000) || '—' },
        ...(mc ? [] : [{ name: '⚠️ Before Accept', value: 'Link your account: run **/link** here and enter the code in Atomic Client (**Discord → Link account**).' }]),
      )],
    components: [new ActionRowBuilder().addComponents(
      new ButtonBuilder().setCustomId('beta_accept').setLabel('✅ Accept').setStyle(ButtonStyle.Success),
      new ButtonBuilder().setCustomId('beta_decline').setLabel('❌ Decline').setStyle(ButtonStyle.Danger),
      new ButtonBuilder().setCustomId('ticket_close').setLabel('🔒 Close').setStyle(ButtonStyle.Secondary),
    )],
    allowedMentions: { users: [i.user.id], roles: dev ? [dev.id] : [] },
  });
  const logCh = findChannel(g, CH.ticketLogs);
  if (logCh) await logCh.send(`🧪 New **Beta application** ${ch} by ${i.user.tag}`).catch(() => {});
  return i.editReply(`Application sent: ${ch}`);
}

// Role is the main thing. Accept needs no form: it uses the latest build the owner posted in #beta-builds.
// Accept: the owner gives the build in a popup. Then the applicant gets the role, a DM, and the in-game tag.
async function betaAccept(i) {
  if (!isDeveloper(i.member)) return i.reply(eph('Developer only.'));
  const parts = i.channel.topic?.split(':') || [];
  if (parts[2] !== 'beta') return i.reply(eph('This is not a beta ticket.'));
  let mc;
  try { mc = await linkedName(parts[1]); } catch (e) { return i.reply(eph(`Could not check the link: ${e.message}`)); }
  if (!mc) return i.reply(eph(NOT_LINKED));
  return i.showModal(new ModalBuilder().setCustomId('beta_accept_modal').setTitle('Send the beta build').addComponents(
    field('version', 'Version', TextInputStyle.Short, 'e.g. 1.0.0-beta.3'),
    field('link', 'Download link (https://)', TextInputStyle.Short, 'https://...'),
  ));
}

async function betaAcceptSubmit(i) {
  if (!isDeveloper(i.member)) return i.reply(eph('Developer only.'));
  const parts = i.channel.topic?.split(':') || [];
  if (parts[2] !== 'beta') return i.reply(eph('This is not a beta ticket.'));
  const version = i.fields.getTextInputValue('version').trim();
  const link = i.fields.getTextInputValue('link').trim();
  if (!version || !/^https:\/\/\S+$/.test(link)) return i.reply(eph('Need a version and a link starting with https://'));
  await i.deferReply({ flags: MessageFlags.Ephemeral });
  const uid = parts[1];
  let mcName;
  try { mcName = await linkedName(uid); } catch (e) { return i.editReply(`Could not check the link: ${e.message}`); }
  if (!mcName) return i.editReply(NOT_LINKED);
  const build = { version, link };
  await setLatest(build);

  const role = findRole(i.guild, ROLES.beta);
  if (!role) return i.editReply('Beta Tester role missing. Run /setup.');
  const member = await i.guild.members.fetch(uid).catch(() => null);
  if (!member) return i.editReply('Applicant is no longer on the server.');
  await member.roles.add(role);

  const tickets = findChannel(i.guild, CH.ticket) ?? 'the ticket channel';
  const welcome = new EmbedBuilder().setColor(BETA_COLOR).setTitle('🧪 Welcome to the Atomic Client beta!')
    .setDescription(`Thank you for helping us test. You are a **Beta Tester** now.\n\n**Latest build: ${build.version}**\n${build.link}`)
    .addFields({ name: 'Next steps', value: `• Install the build and play with it.\n• Found a bug or a crash? Open a ticket in ${tickets}. Add your log and steps.` })
    .setFooter({ text: 'New builds are posted in the Beta News channel.' });
  const dm = await member.send({ embeds: [welcome] }).then(() => true).catch(() => false);
  await i.channel.send(dm
    ? `✅ **Accepted.** ${member} is a Beta Tester now. The build link was sent by DM.`
    : `✅ **Accepted.** ${member} is a Beta Tester now. DMs are closed, so the link is posted here:`);
  if (!dm) await i.channel.send({ embeds: [welcome] });

  // In-game tag and beta cape: the relay sets the beta flag on the linked account.
  const secret = process.env.CREATOR_SECRET;
  let relay = 'CREATOR_SECRET not set, in-game tag not sent.';
  if (secret) {
    relay = await fetch(`${RELAY_URL}/api/beta`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${secret}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: mcName, discordId: uid }),
    }).then(async (r) => {
      const t = (await r.text()).trim();
      return r.status === 200 && t === 'ok' ? 'in-game tag set.' : `relay answered ${r.status} (${cut(t, 100)}): in-game tag not set.`;
    }).catch((e) => `relay not reachable (${e.message}): in-game tag not set.`);
  }
  return i.editReply(`Accepted. DM ${dm ? 'sent' : 'failed (DMs closed)'}. Relay: ${relay}`);
}

// Heuristic only: the bot cannot verify ownership, so it ranks by what the claim contains.
function legalPriority({ what = '', proof = '', reason = '' }) {
  const link = /https?:\/\/\S+/;
  if (!link.test(what)) return 'can wait (no link to the content)';
  if (!link.test(proof)) return 'real problem (no proof link)';
  if (/personal|private|dox|threat|harass|scam|address|phone|minor/i.test(reason)) return 'EXTREME (personal data or threat, act now)';
  return 'high priority (links for content and proof)';
}

module.exports = {
  legalPriority,
  showBetaForm, createBetaTicket, betaAccept, betaAcceptSubmit,
  showTicketForm, createTicket, claimTicket, closeTicket, eph,
  showCreatorForm, createCreatorTicket, creatorAccept, showDeclineForm, declineCreator, validateCreatorForm, ensureCreatorRole,
};
