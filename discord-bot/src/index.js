require('dotenv').config();
const {
  Client, GatewayIntentBits: I, SlashCommandBuilder, PermissionFlagsBits: P, EmbedBuilder, MessageFlags, AttachmentBuilder,
} = require('discord.js');
const { ROLES, CH, COLOR, COSMETIC_TYPE_TAGS } = require('./config');
const { setupServer } = require('./setup');
const sup = require('./support');
const modrinth = require('./modrinth');
const { buildCard, createLinkCode, linkedName, awardChatXp } = require('./card');
const automod = require('./automod');
const beta = require('./beta');
const bugreport = require('./bugreport');
const betasync = require('./betasync');
const forumGuard = require('./forum');
const moderation = require('./moderation');
const { isStaff, findChannel, findRole, botLog, cut } = require('./util');

if (!process.env.DISCORD_TOKEN) {
  console.error('DISCORD_TOKEN fehlt. Kopiere .env.example nach .env und trage den Token ein.');
  process.exit(1);
}

const client = new Client({ intents: [I.Guilds, I.GuildMembers, I.GuildMessages, I.MessageContent] });
const eph = sup.eph;

const COMMANDS = [
  new SlashCommandBuilder().setName('setup').setDescription('Sets up the whole server (roles, channels, rules, panels)')
    .setDefaultMemberPermissions(P.Administrator)
    .addBooleanOption((o) => o.setName('fresh').setDescription('Re-post the rules, welcome, download and ticket panels')),
  new SlashCommandBuilder().setName('news').setDescription('Post an announcement')
    .setDefaultMemberPermissions(P.ManageMessages)
    .addStringOption((o) => o.setName('title').setDescription('Title').setRequired(true))
    .addStringOption((o) => o.setName('text').setDescription('Text (\\n = new line)').setRequired(true))
    .addBooleanOption((o) => o.setName('ping').setDescription('Mention the News Ping role')),
  new SlashCommandBuilder().setName('me').setDescription('Show your own Atomic player card'),
  new SlashCommandBuilder().setName('card').setDescription('Show an Atomic player card (rank, level, cosmetics)')
    .addStringOption((o) => o.setName('name').setDescription('Minecraft name (empty = your own card)').setMaxLength(16)),
  new SlashCommandBuilder().setName('link').setDescription('Get a code to link your Minecraft account'),
  new SlashCommandBuilder().setName('unban').setDescription('Unban a user by ID')
    .setDefaultMemberPermissions(P.BanMembers)
    .addStringOption((o) => o.setName('user_id').setDescription('Discord user ID').setRequired(true)),
  new SlashCommandBuilder().setName('untimeout').setDescription('Remove a timeout')
    .setDefaultMemberPermissions(P.ModerateMembers)
    .addUserOption((o) => o.setName('user').setDescription('Member').setRequired(true)),
  new SlashCommandBuilder().setName('strikes').setDescription('Send a user’s moderation report to #owner-reports')
    .setDefaultMemberPermissions(P.ModerateMembers)
    .addUserOption((o) => o.setName('user').setDescription('Member').setRequired(true)),
  new SlashCommandBuilder().setName('bugs').setDescription('Bug and crash tickets as one HTML file (print to PDF)')
    .setDefaultMemberPermissions(P.Administrator),
  new SlashCommandBuilder().setName('unbeta').setDescription('Remove a member from the beta and their in-game beta tag')
    .setDefaultMemberPermissions(P.Administrator)
    .addUserOption((o) => o.setName('user').setDescription('Member').setRequired(true)),
  new SlashCommandBuilder().setName('cosmetics').setDescription('Accepted cosmetic posts as one HTML file; sets them to In review'),
  new SlashCommandBuilder().setName('ideas').setDescription('Idea posts as one HTML file; sets listed posts to Under Review'),
  new SlashCommandBuilder().setName('status').setDescription('Set the status tag of this forum post')
    .addStringOption((o) => o.setName('tag').setDescription('Status').setRequired(true).addChoices(
      ...['Under Review', 'Planned', 'In Progress', 'Implemented', 'Declined', 'New', 'In review', 'Accepted']
        .map((n) => ({ name: n, value: n })),
    )),
  new SlashCommandBuilder().setName('update-test').setDescription('Re-post the latest Modrinth version (test)')
    .setDefaultMemberPermissions(P.ManageMessages),
].map((c) => c.toJSON());

async function registerCommands(guild) {
  await guild.commands.set(COMMANDS).catch((e) => console.error('Commands:', e.message));
}

client.once('clientReady', async () => {
  console.log(`Eingeloggt als ${client.user.tag}`);
  console.log(`Einladungslink: https://discord.com/oauth2/authorize?client_id=${client.user.id}&scope=bot%20applications.commands&permissions=8`);
  for (const g of client.guilds.cache.values()) {
    await registerCommands(g);
    await sup.ensureCreatorRole(g).catch((e) => console.error('Creator role:', e.message));
    // shortcut: one-time rename of the cosmetics tag, remove this line after it ran once
    await forumGuard.renameTag(g, 'In client', 'Implemented').catch((e) => console.error('Tag rename:', e.message));
  }
  modrinth.start(client);
  beta.start(client);
  betasync.start(client);
});
client.on('guildCreate', registerCommands);

client.on('guildMemberUpdate', (o, n) => {
  const role = findRole(n.guild, ROLES.beta);
  if (!role) return;
  const had = o.roles.cache.has(role.id), has = n.roles.cache.has(role.id);
  if (had !== has) betasync.syncRoleChange(n, has);
});
client.on('guildMemberRemove', (m) => {
  const role = findRole(m.guild, ROLES.beta);
  if (role && m.roles.cache.has(role.id)) betasync.syncRoleChange(m, false);
});

// Forum status and list commands: Admin, Owner or Developer.
const hasRight = (i) => i.memberPermissions.has(P.Administrator) || i.member.roles.cache.some((r) => [ROLES.owner, ROLES.dev].includes(r.name));

async function onCommand(i) {
  if (i.commandName === 'setup') {
    if (!i.memberPermissions.has(P.Administrator)) return i.reply(eph('Admins only.'));
    await i.deferReply({ flags: MessageFlags.Ephemeral });
    return i.editReply(cut(await setupServer(i.guild, { fresh: !!i.options.getBoolean('fresh') }), 1900));
  }
  if (i.commandName === 'link') {
    await i.deferReply({ flags: MessageFlags.Ephemeral });
    try {
      const code = await createLinkCode(i.user.id, i.user.username);
      if (i.member) betasync.watchLink(i.member);
      return i.editReply(`Your link code: **${code}**\nIn Atomic Client: **Discord → Link account**, type the code. Valid 10 minutes.`);
    } catch (e) {
      return i.editReply(`Could not create a code: ${e.message}`);
    }
  }
  const typed = i.options.getString('name');
  if (i.commandName === 'me' || (i.commandName === 'card' && !typed)) {
    await i.deferReply();
    try {
      const name = await linkedName(i.user.id);
      if (!name) return i.editReply('Not linked yet. Use /link, then type the code in Atomic Client.');
      return i.editReply(await buildCard(name));
    } catch (e) {
      return i.editReply(`Relay error: ${e.message}`);
    }
  }
  if (i.commandName === 'card') {
    await i.deferReply();
    return i.editReply(await buildCard(typed));
  }
  if (!isStaff(i.member)) return i.reply(eph('Staff only.'));

  if (i.commandName === 'unban') {
    const id = i.options.getString('user_id').trim();
    if (!/^\d{17,20}$/.test(id)) return i.reply(eph('Give a numeric user ID.'));
    const ok = await i.guild.bans.remove(id, `Unban by ${i.user.tag}`).then(() => true).catch(() => false);
    if (ok) automod.clearStrikes(id);
    return i.reply(eph(ok ? `Unbanned ${id}.` : `Could not unban ${id} (not banned, or missing permission).`));
  }
  if (i.commandName === 'untimeout') {
    const member = await i.guild.members.fetch(i.options.getUser('user').id).catch(() => null);
    if (!member) return i.reply(eph('Member not found.'));
    const ok = await member.timeout(null, `Untimeout by ${i.user.tag}`).then(() => true).catch(() => false);
    return i.reply(eph(ok ? `Timeout removed for ${member}.` : 'Could not remove the timeout (check bot role position).'));
  }
  if (i.commandName === 'strikes') {
    const u = i.options.getUser('user');
    const list = automod.strikesOf(u.id);
    await automod.sendReport(i.guild, u.id, u.tag, list, 'report requested');
    return i.reply(eph(`${list.length} strikes in 14 days. Report sent to #owner-reports.`));
  }

  if (i.commandName === 'news') {
    const ch = findChannel(i.guild, CH.news);
    if (!ch) return i.reply(eph('Announcements channel missing. Run /setup.'));
    const role = findRole(i.guild, ROLES.news);
    const ping = i.options.getBoolean('ping') && role;
    await ch.send({
      content: ping ? `${role}` : undefined,
      embeds: [new EmbedBuilder().setColor(COLOR).setTitle(i.options.getString('title'))
        .setDescription(i.options.getString('text').replace(/\\n/g, '\n')).setTimestamp()],
      allowedMentions: { roles: ping ? [role.id] : [] },
    });
    return i.reply(eph(`Posted in ${ch}.`));
  }

  if (i.commandName === 'bugs') {
    if (!i.memberPermissions.has(P.Administrator)) return i.reply(eph('Admins only.'));
    await i.deferReply({ flags: MessageFlags.Ephemeral });
    const reports = await bugreport.embedFiles(await bugreport.collect(i.guild));
    const file = new AttachmentBuilder(Buffer.from(bugreport.renderHtml(reports), 'utf8'), { name: `atomic-bug-report-${new Date().toISOString().slice(0, 10)}.html` });
    for (const r of reports) await r.channel.send(`📋 This ticket was summarized into an .html file (${file.name}). Your problem will be looked at soon.`).catch(() => {});
    return i.editReply({ content: `${reports.length} claimed bug and crash tickets. Open the file in Chrome, then Print → Save as PDF.`, files: [file] });
  }

  if (i.commandName === 'cosmetics' || i.commandName === 'ideas') {
    if (!hasRight(i)) return i.reply(eph('Owner, Developer or Admin only.'));
    await i.deferReply({ flags: MessageFlags.Ephemeral });
    const key = i.commandName;
    const r = await forumGuard.listAndSet(i.guild, key).catch((e) => ({ error: e.message }));
    if (r.error) return i.editReply(r.error);
    const file = new AttachmentBuilder(Buffer.from(bugreport.renderHtml(await bugreport.embedFiles(r.reports), `Atomic Client: ${r.cfg.title}`), 'utf8'), { name: `atomic-${key}-${new Date().toISOString().slice(0, 10)}.html` });
    return i.editReply({ content: `${r.total} posts listed. ${r.set} set to ${r.cfg.set}, ${r.skipped} flagged and skipped.`, files: [file] });
  }

  if (i.commandName === 'status') {
    if (!hasRight(i)) return i.reply(eph('Owner, Developer or Admin only.'));
    const post = i.channel;
    if (!post?.isThread?.() || !forumGuard.keyOf(post.parent)) return i.reply(eph('Run this inside an ideas or cosmetics post.'));
    const tag = i.options.getString('tag');
    try { await forumGuard.setStatus(post, tag); } catch (e) { return i.reply(eph(e.message)); }
    return i.reply(eph(`Status set to ${tag}.`));
  }

  if (i.commandName === 'unbeta') {
    if (!i.memberPermissions.has(P.Administrator)) return i.reply(eph('Admins only.'));
    await i.deferReply({ flags: MessageFlags.Ephemeral });
    const member = await i.guild.members.fetch(i.options.getUser('user').id).catch(() => null);
    const role = findRole(i.guild, ROLES.beta);
    if (!member || !role) return i.editReply('Member or Beta Tester role not found.');
    if (!member.roles.cache.has(role.id)) return i.editReply(`${member} is not a Beta Tester.`);
    await member.roles.remove(role);
    const result = await betasync.syncRoleChange(member, false);
    await member.send('Your Atomic Client beta access was removed. To get back in, apply again in the beta channel and link your account with /link.').catch(() => {});
    return i.editReply(`${member} removed from the beta. In-game tag: ${result === 'off' ? 'removed' : 'not linked, nothing to remove'}.`);
  }

  if (i.commandName === 'update-test') {
    await i.deferReply({ flags: MessageFlags.Ephemeral });
    const v = await modrinth.announceLatest(client);
    return i.editReply(`Version ${v.version_number} posted.`);
  }
}

async function toggleRole(i, name, text) {
  const role = findRole(i.guild, name);
  if (!role) return i.reply(eph('Role missing. An admin must run /setup.'));
  const has = i.member.roles.cache.has(role.id);
  await (has ? i.member.roles.remove(role) : i.member.roles.add(role));
  return i.reply(eph(`${text} ${has ? 'turned off' : 'turned on'}.`));
}

async function acceptRules(i) {
  const role = findRole(i.guild, ROLES.member);
  if (!role) return i.reply(eph('Role missing. An admin must run /setup.'));
  if (i.member.roles.cache.has(role.id)) return i.reply(eph('You already accepted the rules.'));
  await i.member.roles.add(role);
  return i.reply(eph('Thanks! All channels are unlocked now. Welcome to Atomic Client.'));
}

async function onButton(i) {
  const id = i.customId;
  if (id === 'rules_accept') return acceptRules(i);
  if (id === 'role:updates') return toggleRole(i, ROLES.updates, 'Update Ping');
  if (id === 'role:news') return toggleRole(i, ROLES.news, 'News Ping');
  if (id.startsWith('ticket_open:')) return sup.showTicketForm(i);
  if (id === 'ticket_claim') return sup.claimTicket(i);
  if (id === 'ticket_close') return sup.closeTicket(i);
  if (id === 'creator_apply') return sup.showCreatorForm(i);
  if (id === 'beta_apply') return sup.showBetaForm(i);
  if (id === 'beta_accept') return sup.betaAccept(i);
  if (id === 'beta_decline') return sup.showDeclineForm(i);
  if (id === 'creator_accept') return sup.creatorAccept(i);
  if (id === 'creator_decline') return sup.showDeclineForm(i);
}

client.on('interactionCreate', async (i) => {
  try {
    if (i.isChatInputCommand()) return await onCommand(i);
    if (i.isButton() && i.customId.startsWith('appeal_start:')) return await automod.appealStart(i);
    if (i.isButton() && i.customId.startsWith('appeal_accept:')) return await automod.appealAccept(i);
    if (i.isModalSubmit() && i.customId.startsWith('appeal_modal:')) return await automod.appealSubmit(i);
    if (i.isButton() && /^appeal_(ok|no):/.test(i.customId)) return await automod.appealDecide(i);
    if (i.isButton()) return await onButton(i);
    if (i.isModalSubmit() && /^(ticket_modal|beta_modal|creator_modal|creator_decline_modal)/.test(i.customId)) {
      const why = [...i.fields.fields.values()].map((f) => moderation.check(f.value)).find(Boolean);
      if (why) return i.reply(eph(why));
    }
    if (i.isModalSubmit() && i.customId.startsWith('ticket_modal:')) return await sup.createTicket(i);
    if (i.isModalSubmit() && i.customId === 'beta_modal') return await sup.createBetaTicket(i);
    if (i.isModalSubmit() && i.customId === 'beta_accept_modal') return await sup.betaAcceptSubmit(i);
    if (i.isModalSubmit() && i.customId === 'creator_modal') return await sup.createCreatorTicket(i);
    if (i.isModalSubmit() && i.customId === 'creator_decline_modal') return await sup.declineCreator(i);
  } catch (e) {
    console.error(e);
    const m = eph(`Error: ${e.message}`);
    (i.deferred || i.replied ? i.followUp(m) : i.reply(m)).catch(() => {});
  }
});

// Protection: official sources only. Staff is exempt. Tickets may contain crash logs.
client.on('messageCreate', async (m) => {
  if (m.guild && m.member && !m.author.bot && m.channel.topic?.startsWith('ticket:') && !isStaff(m.member)) {
    const why = moderation.check(m.content);
    if (why) {
      await m.delete().catch(() => {});
      const note = await m.channel.send(`${m.author} ${why}`).catch(() => null);
      if (note) setTimeout(() => note.delete().catch(() => {}), 10e3);
      return;
    }
  }
  if (m.guild && m.channel.name === CH.betaBuilds && !m.author.bot) return beta.checkBuilds(m.guild).catch((e) => console.error('beta:', e.message));
  if (m.author.bot || !m.guild || !m.member || isStaff(m.member)) return;
  const removed = await automod.handle(m).catch((e) => console.error('automod:', e.message));
  if (!removed && !m.channel.topic?.startsWith('ticket:')) await awardChatXp(m.author.id).catch((e) => console.error('xp:', e.message));
});

// Editing a link in afterwards must not get around the rules.
client.on('messageUpdate', async (before, m) => {
  if (m.partial || before.content === m.content || m.author.bot || !m.guild || !m.member || isStaff(m.member)) return;
  await automod.handle(m, { repeat: false }).catch((e) => console.error('automod:', e.message));
});

// Cosmetic forum: one type tag, New tag added, max 3 open posts per person. Bot-made posts (rules) are skipped.
client.on('threadUpdate', (o, n) => forumGuard.guard(n).catch((e) => console.error('guard:', e.message)));

client.on('threadCreate', async (t) => {
  try {
    const forum = t.parent;
    if (!forum || t.ownerId === client.user.id) return;
    if (forum.name === CH.cosmetics || forum.name === CH.ideas) {
      const starter = await t.fetchStarterMessage().catch(() => null);
      const why = moderation.check(`${t.name}\n${starter?.content ?? ''}`);
      if (why) {
        const u = await client.users.fetch(t.ownerId).catch(() => null);
        await u?.send(`Your post "${t.name}" was removed. ${why}`).catch(() => {});
        return t.delete().catch(() => {});
      }
    }
    if (forum.name === CH.ideas) return forumGuard.guard(t);
    if (forum.name !== CH.cosmetics) return;
    const tagName = (id) => forum.availableTags.find((x) => x.id === id)?.name;
    const applied = t.appliedTags.map(tagName);
    const types = applied.filter((n) => COSMETIC_TYPE_TAGS.includes(n));
    const open = (await forum.threads.fetchActive()).threads.filter((x) => x.ownerId === t.ownerId && x.id !== t.id).size;
    if (open >= 3 || types.length !== 1) {
      const why = open >= 3 ? 'you already have 3 open posts' : 'pick exactly one type tag (Wings, Cape, Hat, Backpack, Pet, Emote or Other)';
      await t.send(`<@${t.ownerId}> this post was locked: ${why}. Open a new post once fixed.`);
      return t.setLocked(true);
    }
    await forumGuard.setStatus(t, 'New');
  } catch (e) { console.error('threadCreate:', e); }
});

process.on('unhandledRejection', (e) => console.error('unhandledRejection:', e));
client.login(process.env.DISCORD_TOKEN);
