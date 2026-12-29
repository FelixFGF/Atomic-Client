require('dotenv').config();

const SLUG = process.env.MODRINTH_SLUG || 'atomic-client';
const COLOR = 0x00c8ff;
const UA = `AtomicClientBot/1.0 (Discord bot for ${SLUG})`;

// Only these sources are official.
const OFFICIAL = {
  modrinth: `https://modrinth.com/project/${SLUG}`,
  relay: 'https://atomic-relay.felixfgf-live.workers.dev/',
  site: 'https://atomic-mc.netlify.app/',
  discord: 'https://dsc.gg/atomic-client',
};

// shortcut: static domain list, add new official sites here or via EXTRA_ALLOWED_DOMAINS.
const ALLOWED_DOMAINS = [
  ...Object.values(OFFICIAL).map((u) => new URL(u).hostname),
  'modrinth.com',
  'discord.com',
  'discordapp.com',
  'discordapp.net',
  'tenor.com',
  'giphy.com',
  ...(process.env.EXTRA_ALLOWED_DOMAINS || '').split(',').map((s) => s.trim().toLowerCase()).filter(Boolean),
];
// Extra domains allowed only inside tickets (crash logs).
const TICKET_DOMAINS = ['mclo.gs', 'tiktok.com']; // creator tickets need the TikTok clip link

const ROLES = {
  owner: 'Owner',
  dev: 'Developer',
  mod: 'Moderator',
  helper: 'Helper',
  beta: 'Beta Tester',
  contributor: 'Contributor',
  member: 'Member',
  updates: 'Update Ping',
  news: 'News Ping',
  creator: 'Creator',
};
const STAFF_ROLES = [ROLES.owner, ROLES.dev, ROLES.mod, ROLES.helper];

const CAT = {
  info: '📌 INFORMATION',
  community: '💬 COMMUNITY',
  support: '🔧 SUPPORT',
  voice: '🔊 VOICE',
  staff: '🔒 STAFF',
  tickets: '🎫 TICKETS',
};

const CH = {
  welcome: '👋・welcome',
  rules: '📜・rules',
  news: '📢・announcements',
  updates: '🚀・updates',
  download: '📥・downloads',
  general: '💬・general',
  media: '📷・media',
  polls: '📊・polls',
  ideas: '💡・ideas',
  help: '❓・help',
  ticket: '🎫・create-ticket',
  staffChat: '🔒・staff-chat',
  devChat: '💻・dev-chat',
  ticketLogs: '🧾・ticket-logs',
  botLogs: '🤖・bot-logs',
  voiceGeneral: '🔊 General',
  voiceGaming: '🎮 Gaming',
  voiceStaff: '🔒 Staff Voice',
  creatorProgramme: '🌟・apply-creator',
  cosmetics: '🎨・cosmetics',
};

// Relay for the creator rank. Secret comes from CREATOR_SECRET (environment), never from code.
const RELAY_URL = OFFICIAL.relay.replace(/\/$/, '');
const CREATOR_COLOR = 0xff9f4a;

const COSMETIC_TAGS = [
  { name: 'Wings', emoji: '🪽' },
  { name: 'Cape', emoji: '🧣' },
  { name: 'Hat', emoji: '🎩' },
  { name: 'Backpack', emoji: '🎒' },
  { name: 'Pet', emoji: '🐾' },
  { name: 'Emote', emoji: '💬' },
  { name: 'Other', emoji: '💭' },
  { name: 'New', emoji: '🆕', moderated: true },
  { name: 'In review', emoji: '👀', moderated: true },
  { name: 'Accepted', emoji: '✅', moderated: true },
  { name: 'Declined', emoji: '❌', moderated: true },
  { name: 'In client', emoji: '🎮', moderated: true },
];
const COSMETIC_TYPE_TAGS = COSMETIC_TAGS.filter((t) => !t.moderated).map((t) => t.name);

const IDEA_TAGS = [
  { name: 'Feature', emoji: '✨' },
  { name: 'Improvement', emoji: '🔧' },
  { name: 'UI & Design', emoji: '🎨' },
  { name: 'Performance', emoji: '⚡' },
  { name: 'Other', emoji: '💭' },
  { name: 'Under Review', emoji: '👀', moderated: true },
  { name: 'Planned', emoji: '📅', moderated: true },
  { name: 'In Progress', emoji: '🚧', moderated: true },
  { name: 'Implemented', emoji: '✅', moderated: true },
  { name: 'Declined', emoji: '❌', moderated: true },
];

const TICKET_TYPES = {
  crash: { label: 'Game Crash', emoji: '💥', style: 'Danger', ping: 'dev', hint: 'Attach your latest.log / crash report file, or paste a mclo.gs link.' },
  bug: { label: 'Bug Report', emoji: '🐞', style: 'Primary', ping: 'dev', hint: 'Screenshots or a short video help a lot.' },
  support: { label: 'Support', emoji: '❓', style: 'Secondary', ping: 'helper', hint: 'A team member will help you soon.' },
  report: { label: 'Report a User / Scam', emoji: '🚨', style: 'Secondary', ping: 'mod', hint: 'Include screenshots and the user ID or name.' },
};

// One category per ticket type, so staff see them sorted. Creator comes first.
const TICKET_CAT = {
  creator: '⭐ CREATOR APPLICATIONS',
  crash: '💥 GAME CRASHES',
  bug: '🐞 BUG REPORTS',
  support: '❓ SUPPORT',
  report: '🚨 USER REPORTS',
};

const RULES = [
  '**1. Be respectful.** No insults, hate speech, harassment, discrimination or threats.',
  '**2. No spam or self-promotion.** No ads, invite links, mass pings or repeated messages.',
  '**3. Official downloads only.** Atomic Client is only available from the official sources in <#DOWNLOADS>. Links and files from anywhere else are removed automatically. Staff will **never** ask for your password, token or account details.',
  '**4. Use the right channel.** Crashes and bugs go into a ticket in <#TICKET>, ideas into <#IDEAS>, questions into <#HELP>.',
  '**5. English in public channels.** So everyone can follow along and moderators can help.',
  '**6. Keep it clean.** No NSFW, gore, piracy or illegal content. No sharing of cheats and no advertising of other clients.',
  '**7. No impersonation or ban evasion.** Never pretend to be staff or part of the Atomic Client team.',
  '**8. Follow Discord\'s Terms of Service and Community Guidelines.**',
  '**9. Staff decisions are final.** If you disagree, open a ticket and stay polite.',
];

module.exports = {
  SLUG, COLOR, UA, OFFICIAL, ALLOWED_DOMAINS, TICKET_DOMAINS, ROLES, STAFF_ROLES, CAT, CH, IDEA_TAGS, TICKET_TYPES, RULES,
  RELAY_URL, CREATOR_COLOR, COSMETIC_TAGS, COSMETIC_TYPE_TAGS, TICKET_CAT,
};
