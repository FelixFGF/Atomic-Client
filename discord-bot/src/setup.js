const fs = require('fs');
const path = require('path');
const {
  ChannelType, PermissionFlagsBits: P, EmbedBuilder, ActionRowBuilder, ButtonBuilder, ButtonStyle, AttachmentBuilder,
  GuildVerificationLevel, GuildExplicitContentFilter, GuildDefaultMessageNotifications,
} = require('discord.js');
const { ROLES, STAFF_ROLES, CAT, CH, OFFICIAL, SLUG, RULES, UA, COLOR, IDEA_TAGS, TICKET_TYPES, CREATOR_COLOR, COSMETIC_TAGS, BETA_COLOR } = require('./config');
const { linkButton } = require('./util');

const VIEW = [P.ViewChannel, P.ReadMessageHistory];
const WRITE = [P.SendMessages, P.AddReactions, P.AttachFiles, P.EmbedLinks, P.CreatePublicThreads, P.SendMessagesInThreads];
const VOICE = [P.ViewChannel, P.Connect, P.Speak, P.Stream, P.UseVAD];
const TEXTY = [ChannelType.GuildText, ChannelType.GuildAnnouncement];

const mkRole = async (guild, name, data) =>
  guild.roles.cache.find((r) => r.name === name) ?? guild.roles.create({ name, reason: 'Atomic Client setup', ...data });

async function ensure(guild, c) {
  const { name, parent, topic, overwrites } = c;
  const isCat = c.type === ChannelType.GuildCategory;
  const community = guild.features.includes('COMMUNITY');
  const want = isCat ? c.type
    : c.voice ? ChannelType.GuildVoice
    : c.forum ? ChannelType.GuildForum
    : c.announce && community ? ChannelType.GuildAnnouncement
    : ChannelType.GuildText;

  const ch = guild.channels.cache.find((x) => x.name === name && (isCat ? x.type === want : x.type !== ChannelType.GuildCategory));
  if (ch) {
    await ch.permissionOverwrites.set(overwrites);
    if (parent && ch.parentId !== parent.id) await ch.setParent(parent.id, { lockPermissions: false });
    if (ch.type !== want && TEXTY.includes(ch.type) && TEXTY.includes(want)) await ch.setType(want);
    return ch;
  }
  return guild.channels.create({
    name, type: want, parent: parent?.id, permissionOverwrites: overwrites,
    ...(isCat || c.voice ? {} : { topic }),
    ...(c.forum ? { availableTags: (c.tags || IDEA_TAGS).map((t) => ({ name: t.name, moderated: !!t.moderated, emoji: { id: null, name: t.emoji } })) } : {}),
    ...(c.slow ? { rateLimitPerUser: 600 } : {}), // shortcut: slowmode only set on create; change it by hand if you edit later
  });
}

async function post(ch, payload, fresh) {
  const mine = (await ch.messages.fetch({ limit: 20 })).filter((m) => m.author.id === ch.client.user.id);
  if (mine.size && !fresh) return;
  for (const m of mine.values()) await m.delete().catch(() => {});
  const icon = path.join(__dirname, '..', 'assets', 'icon.png');
  await ch.send({ ...payload, files: fs.existsSync(icon) ? [new AttachmentBuilder(icon, { name: 'icon.png' })] : [] });
}

async function iconBuffer() {
  const local = path.join(__dirname, '..', 'assets', 'icon.png');
  if (fs.existsSync(local)) return fs.readFileSync(local);
  const p = await (await fetch(`https://api.modrinth.com/v2/project/${SLUG}`, { headers: { 'User-Agent': UA } })).json();
  if (!p.icon_url) throw new Error('no icon on Modrinth');
  return Buffer.from(await (await fetch(p.icon_url)).arrayBuffer());
}

async function bannerBuffer() {
  const { createCanvas, loadImage } = require('@napi-rs/canvas');
  const img = await loadImage(fs.readFileSync(path.join(__dirname, '..', 'assets', 'banner.png')));
  const c = createCanvas(960, 540);
  const x = c.getContext('2d');
  x.fillStyle = '#0a1822';
  x.fillRect(0, 0, 960, 540);
  const h = Math.round(960 * img.height / img.width);
  x.drawImage(img, 0, (540 - h) / 2, 960, h);
  return c.encode('png');
}

async function setupServer(guild, { fresh = false } = {}) {
  const log = [];
  await guild.roles.fetch();
  await guild.channels.fetch();
  const everyone = guild.roles.everyone.id;

  // Roles
  const R = {};
  R.owner = await mkRole(guild, ROLES.owner, { color: 0xff3b3b, hoist: true, permissions: [P.Administrator] });
  R.dev = await mkRole(guild, ROLES.dev, { color: COLOR, hoist: true, permissions: [P.ManageMessages, P.ManageThreads, P.ModerateMembers] });
  R.mod = await mkRole(guild, ROLES.mod, { color: 0x3fb950, hoist: true, permissions: [P.ManageMessages, P.ManageThreads, P.ModerateMembers, P.KickMembers, P.ManageNicknames, P.MuteMembers, P.MoveMembers] });
  R.helper = await mkRole(guild, ROLES.helper, { color: 0x57d6a5, hoist: true, permissions: [P.ManageMessages, P.ManageThreads] });
  R.beta = await mkRole(guild, ROLES.beta, { color: BETA_COLOR, hoist: true });
  await mkRole(guild, ROLES.contributor, { color: 0x00c8ff });
  R.member = await mkRole(guild, ROLES.member, {});
  await mkRole(guild, ROLES.updates, { mentionable: true });
  await mkRole(guild, ROLES.news, { mentionable: true });
  await mkRole(guild, ROLES.creator, { color: CREATOR_COLOR, hoist: true });
  log.push('Rollen ok');

  const staffRoles = STAFF_ROLES.map((n) => R[Object.keys(ROLES).find((k) => ROLES[k] === n)]);
  const perms = (access, ro, voice) => {
    const V = voice ? VOICE : VIEW;
    const W = voice ? [] : WRITE;
    const staff = [...staffRoles, guild.members.me?.roles.highest].filter(Boolean).map((r) => ({ id: r.id, allow: [...V, ...W] }));
    if (access === 'beta') return [{ id: everyone, deny: [P.ViewChannel] }, { id: R.beta.id, allow: ro ? V : [...V, ...W], deny: ro ? W : [] }, ...staff];
    if (access === 'team') return [{ id: everyone, deny: [P.ViewChannel] }, ...staff];
    if (access === 'public') return [{ id: everyone, allow: V, deny: W }, ...staff];
    return [
      { id: everyone, deny: [P.ViewChannel] },
      { id: R.member.id, allow: ro ? V : [...V, ...W], deny: ro ? W : [] },
      ...staff,
    ];
  };

  const LAYOUT = [
    [CAT.info, 'public', [
      { n: CH.welcome, t: 'Start here: read the rules and pick your notification roles.', ro: 1 },
      { n: CH.rules, t: 'Server rules. Accept them to unlock the server.', ro: 1 },
      { n: CH.news, t: 'Official news about Atomic Client.', ro: 1, announce: 1 },
      { n: CH.updates, t: 'New versions, posted automatically from Modrinth.', ro: 1, announce: 1 },
      { n: CH.download, t: 'Official downloads. Only these sources are safe.', ro: 1 },
      { n: CH.creatorProgramme, t: 'Creator programme: apply to get the Creator rank and your own cape.', ro: 1 },
      { n: CH.beta, t: 'Join the Atomic Client beta: apply, test and report bugs.', ro: 1 },
    ]],
    [CAT.beta, 'beta', [
      { n: CH.betaNews, t: 'Beta news for Beta Testers. New builds are posted here automatically.', ro: 1 },
    ]],
    [CAT.community, 'members', [
      { n: CH.general, t: 'General chat. English only, please.' },
      { n: CH.media, t: 'Screenshots, clips and builds.' },
      { n: CH.polls, t: 'Community polls.', ro: 1 },
      { n: CH.ideas, t: 'Share your ideas for Atomic Client. Search first, pick a tag, one idea per post.', forum: 1 },
      { n: CH.cosmetics, t: 'Submit cosmetics for Atomic Client. Read the pinned rules first.', forum: 1, tags: COSMETIC_TAGS, slow: 1 },
    ]],
    [CAT.support, 'members', [
      { n: CH.help, t: 'Ask the community for help.' },
      { n: CH.ticket, t: 'Open a private ticket for crashes, bugs and support.', ro: 1 },
    ]],
    [CAT.voice, 'members', [
      { n: CH.voiceGeneral, voice: 1 },
      { n: CH.voiceGaming, voice: 1 },
    ]],
    [CAT.staff, 'team', [
      { n: CH.staffChat, t: 'Staff only.' },
      { n: CH.devChat, t: 'Development talk.' },
      { n: CH.betaBuilds, t: 'Owner only. Post "<version> <link>" here. The bot posts it to Beta News and gives it to Accept.', owner: 1 },
      { n: CH.ticketLogs, t: 'Ticket events and transcripts.' },
      { n: CH.botLogs, t: 'Bot messages and moderation log.' },
      { n: CH.voiceStaff, voice: 1 },
    ]],
    [CAT.tickets, 'team', []],
  ];

  const C = {};
  const build = async (withCommunity) => {
    for (const [catName, access, chans] of LAYOUT) {
      const cat = await ensure(guild, { name: catName, type: ChannelType.GuildCategory, overwrites: perms(access) });
      for (const c of chans) {
        if (c.forum && !withCommunity) continue;
        const ownerOnly = [{ id: everyone, deny: [P.ViewChannel] }, { id: R.owner.id, allow: [...VIEW, ...WRITE] }, { id: guild.members.me?.roles.highest.id, allow: [...VIEW, ...WRITE] }].filter((o) => o.id);
        C[c.n] = await ensure(guild, { ...c, name: c.n, topic: c.t, parent: cat, overwrites: c.owner ? ownerOnly : perms(access, c.ro, c.voice) });
      }
    }
  };

  // Pass 1: everything that works without Community. Then enable Community. Pass 2: forum + announcement channels.
  await build(false);
  log.push('Channels ok');

  // Icon and banner are set by hand in Discord. The bot never changes them.
  try {
    await guild.setName('Atomic Client');
    log.push('Name ok');
  } catch (e) { log.push(`Name fehlgeschlagen (${e.message}).`); }

  try {
    await guild.edit({
      verificationLevel: GuildVerificationLevel.Medium,
      explicitContentFilter: GuildExplicitContentFilter.AllMembers,
      defaultMessageNotifications: GuildDefaultMessageNotifications.OnlyMentions,
      preferredLocale: 'en-US',
      features: [...new Set([...guild.features, 'COMMUNITY'])],
      rulesChannel: C[CH.rules],
      publicUpdatesChannel: C[CH.botLogs],
      description: 'Official community of Atomic Client, the Minecraft client mod. Get updates, support, share ideas and meet other players.',
    });
    log.push('Community-Modus und Beschreibung ok');
  } catch (e) { log.push(`Community-Modus fehlgeschlagen (${e.message}). Aktiviere ihn manuell (Servereinstellungen > Community), dann /setup nochmal. Ohne Community gibt es kein Ideen-Forum.`); }

  await build(true);
  if (!C[CH.ideas]) log.push('Ideen-Forum uebersprungen (Community fehlt).');

  // Panels
  const emb = (title, desc, color = COLOR) => new EmbedBuilder().setColor(color)
    .setAuthor({ name: 'Atomic Client', iconURL: 'attachment://icon.png' }).setTitle(title).setDescription(desc)
    .setFooter({ text: 'Atomic Client · official community' });
  const row = (...b) => new ActionRowBuilder().addComponents(...b);
  const btn = (id, label, style = ButtonStyle.Primary) => new ButtonBuilder().setCustomId(id).setLabel(label).setStyle(style);
  const ref = (key) => `<#${C[CH[key]]?.id}>`;

  await post(C[CH.welcome], {
    embeds: [emb('Welcome to Atomic Client', 'The official community for the **Atomic Client** Minecraft mod.')
      .addFields(
        { name: '🚀 Getting started', value: `1. Read ${ref('rules')} and accept them.\n2. Pick your notification roles below.\n3. Download only from ${ref('download')}.` },
        { name: '🆘 Need help?', value: `Crashes and bugs: open a ticket in ${ref('ticket')}.\nIdeas: ${ref('ideas')}.` },
      )],
    components: [
      row(btn('role:updates', '🔔 Update Ping', ButtonStyle.Secondary), btn('role:news', '📰 News Ping', ButtonStyle.Secondary)),
      row(linkButton('Modrinth', OFFICIAL.modrinth), linkButton('Website', OFFICIAL.site)),
    ],
  }, fresh);

  await post(C[CH.rules], {
    embeds: [emb('Server Rules', RULES.join('\n\n')
      .replace('<#DOWNLOADS>', ref('download')).replace('<#TICKET>', ref('ticket'))
      .replace('<#IDEAS>', ref('ideas')).replace('<#HELP>', ref('help')))],
    components: [row(btn('rules_accept', '✅ I accept the rules', ButtonStyle.Success))],
  }, fresh);

  await post(C[CH.download], {
    embeds: [emb('Official Sources', 'Only these three sites are real. Anything else is **not** from the team.')
      .addFields(
        { name: '🟢 Modrinth', value: OFFICIAL.modrinth },
        { name: '🔌 Relay', value: OFFICIAL.relay },
        { name: '💬 Discord', value: OFFICIAL.discord },
        { name: '🌐 Website', value: OFFICIAL.site },
        { name: '⚠️ Warning', value: 'Never run a .jar or .exe sent in chat or by DM. Report it in a ticket.' },
      )],
    components: [row(linkButton('Modrinth', OFFICIAL.modrinth), linkButton('Discord', OFFICIAL.discord), linkButton('Website', OFFICIAL.site))],
  }, fresh);

  await post(C[CH.ticket], {
    embeds: [emb('Support Tickets', 'Pick a category. Only you and the team can see the ticket.')
      .addFields(
        ...Object.values(TICKET_TYPES).map((t) => ({ name: `${t.emoji} ${t.label}`, value: t.hint })),
        { name: '📎 Tip', value: 'For a game crash, have your latest.log or crash report ready.' },
      )],
    components: [row(...Object.entries(TICKET_TYPES).map(([k, t]) => btn(`ticket_open:${k}`, `${t.emoji} ${t.label}`, ButtonStyle[t.style])))],
  }, fresh);
  await post(C[CH.creatorProgramme], {
    embeds: [emb('🌟 Creator Programme', 'Become a **Creator** in Atomic Client: the Creator rank, a TikTok button on your player card and your own cape.', CREATOR_COLOR)
      .addFields(
        { name: '✅ Requirements', value: '• At least **100 followers** on TikTok\n• One TikTok clip about Atomic Client with about **1,000 views** (900+ is fine)\n• The name **"Atomic Client"** visible in the picture for the whole clip' },
        { name: '🧢 Cape (optional)', value: 'Have an idea? Describe it or add an image link in the form. You can also leave it empty.' },
        { name: '📝 How to apply', value: 'Press the button and fill in the form. A private ticket opens, and the team checks followers and views.' },
      )],
    components: [row(btn('creator_apply', 'Apply as creator', ButtonStyle.Success))],
  }, fresh);

  await post(C[CH.beta], {
    embeds: [emb('🧪 Atomic Client Beta', 'Test new features before everybody else and help us fix bugs.', BETA_COLOR)
      .addFields(
        { name: '🎁 What you get', value: '• **Beta Tester** role here and a **Beta Tester tag** in the client\n• Your own **Beta Tester cape**' },
        { name: '📝 How to apply', value: 'Press **Apply for the beta**, give a reason, and a private ticket opens. Link your account with **/link** in that ticket. Everything else is optional.' },
        { name: '🐞 What we expect', value: 'Promise to report bugs and crashes through the tickets in ' + ref('ticket') + '. Add your **log**, the **steps to reproduce** and a **screenshot** if you can. One problem per ticket.' },
      )],
    components: [row(
      btn('beta_apply', '🧪 Apply for the beta', ButtonStyle.Success),
    )],
  }, fresh);

  // Pinned rules for the cosmetic forum. The bot owns this post, so the tag check skips it.
  const cos = C[CH.cosmetics];
  if (cos) {
    const RULES_TITLE = 'Submission rules (read first)';
    const existing = [...(await cos.threads.fetchActive()).threads.values(), ...(await cos.threads.fetchArchived()).threads.values()];
    if (fresh || !existing.some((t) => t.name === RULES_TITLE)) {
      const th = await cos.threads.create({
        name: RULES_TITLE,
        message: { embeds: [emb(RULES_TITLE, [
          '• Each post is **one** cosmetic, with at least one image or video and a short description.',
          '• First post must contain: **Minecraft name** of the author, **name of the cosmetic**, **type** (one tag), and a **reference image or sketch**.',
          '• No third-party copyright: no brands, no copies of other people\'s work without permission.',
          '• **Do not upload a finished PNG or model file.** The team builds the cosmetic from your reference.',
          '• Accepted cosmetics are unlocked for **all** players and shown as "by <Minecraft name>".',
          '• By submitting you agree that your name is shown in the client and everybody may use the cosmetic.',
          '• Exactly **one type tag**: Wings, Cape, Hat, Backpack, Pet, Emote, Other.',
          '• At most **3 open posts** per person. Slowmode: 10 minutes between posts.',
        ].join('\n'))] },
      });
      const starter = await th.fetchStarterMessage().catch(() => null);
      await starter?.pin().catch(() => {});
    }
  }

  log.push('Panels ok (Willkommen, Regeln, Downloads, Tickets, Creator-Programm, Beta, Cosmetic-Regeln)');

  // Discord's own AutoMod keeps working while the bot is offline. Trigger types: 3 spam, 4 word presets, 5 mention spam.
  const auto = [
    ['Atomic: slurs and sexual content', 4, { presets: [2, 3] }],
    ['Atomic: spam', 3, undefined],
    ['Atomic: mass mentions', 5, { mentionTotalLimit: 6 }],
  ];
  try {
    const have = await guild.autoModerationRules.fetch();
    for (const [name, triggerType, triggerMetadata] of auto) {
      if (have.some((r) => r.triggerType === triggerType)) { log.push(`AutoMod "${name}": Regel dieser Art existiert schon`); continue; }
      await guild.autoModerationRules.create({
        name, eventType: 1, triggerType, triggerMetadata,
        actions: [{ type: 1 }], enabled: true, exemptRoles: staffRoles.map((r) => r.id),
      }).then(() => log.push(`AutoMod "${name}" ok`)).catch((e) => log.push(`AutoMod "${name}" fehlgeschlagen (${e.message})`));
    }
  } catch (e) { log.push(`AutoMod fehlgeschlagen (${e.message})`); }

  return log.join('\n');
}

module.exports = { setupServer };
