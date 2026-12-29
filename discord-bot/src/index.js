require('dotenv').config();
const {
  Client, GatewayIntentBits: I, SlashCommandBuilder, PermissionFlagsBits: P, EmbedBuilder, MessageFlags,
} = require('discord.js');
const { ROLES, CH, COLOR, COSMETIC_TYPE_TAGS } = require('./config');
const { setupServer } = require('./setup');
const sup = require('./support');
const modrinth = require('./modrinth');
const { buildCard, createLinkCode, linkedName, awardChatXp } = require('./card');
const automod = require('./automod');
const { isStaff, findChannel, findRole, botLog, cut } = require('./util');

if (!process.env.DISCORD_TOKEN) {
  console.error('DISCORD_TOKEN fehlt. Kopiere .env.example nach .env und trage den Token ein.');
  process.exit(1);
}

const client = new Client({ intents: [I.Guilds, I.GuildMessages, I.MessageContent] });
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
  }
  modrinth.start(client);
});
client.on('guildCreate', registerCommands);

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
    if (i.isModalSubmit() && i.customId.startsWith('ticket_modal:')) return await sup.createTicket(i);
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
client.on('threadCreate', async (t) => {
  try {
    const forum = t.parent;
    if (!forum || forum.name !== CH.cosmetics || t.ownerId === client.user.id) return;
    const tagName = (id) => forum.availableTags.find((x) => x.id === id)?.name;
    const applied = t.appliedTags.map(tagName);
    const types = applied.filter((n) => COSMETIC_TYPE_TAGS.includes(n));
    const open = (await forum.threads.fetchActive()).threads.filter((x) => x.ownerId === t.ownerId && x.id !== t.id).size;
    if (open >= 3 || types.length !== 1) {
      const why = open >= 3 ? 'you already have 3 open posts' : 'pick exactly one type tag (Wings, Cape, Hat, Backpack, Pet, Emote or Other)';
      await t.send(`<@${t.ownerId}> this post was locked: ${why}. Open a new post once fixed.`);
      return t.setLocked(true);
    }
    const newTag = forum.availableTags.find((x) => x.name === 'New');
    if (newTag) await t.setAppliedTags([...t.appliedTags, newTag.id]);
  } catch (e) { console.error('threadCreate:', e); }
});

process.on('unhandledRejection', (e) => console.error('unhandledRejection:', e));
client.login(process.env.DISCORD_TOKEN);
