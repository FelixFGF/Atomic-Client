require('dotenv').config();

const SLUG = process.env.MODRINTH_SLUG || 'atomic-client';
const COLOR = 0x14d9c6;
const BETA_COLOR = 0x2f80ed;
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
  beta: '🧪 BETA',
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
  beta: '🧪・beta',
  betaNews: '📢・beta-news',
  betaBuilds: '🧪・beta-builds',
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
  { name: 'Implemented', emoji: '🎮', moderated: true },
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
  legal: { label: 'Legal / Ownership claim', emoji: '⚖️', style: 'Danger', ping: 'owner', hint: 'Proof of ownership required. Verified claims are removed or changed without delay.' },
};

// One category per ticket type, so staff see them sorted. Creator comes first.
const TICKET_CAT = {
  creator: '⭐ CREATOR APPLICATIONS',
  beta: '🧪 BETA APPLICATIONS',
  crash: '💥 GAME CRASHES',
  bug: '🐞 BUG REPORTS',
  support: '❓ SUPPORT',
  report: '🚨 USER REPORTS',
  legal: '⚖️ LEGAL CLAIMS',
};

const RULES = [
  "**1. Be respectful.** Jokes and light roasting are fine. No attacks on race, religion, gender, sexuality, disability or appearance. Insults that go too far are removed.",
  "**2. No slurs or threats.** Slurs are blocked automatically. Threats lead to a ban.",
  "**3. No spam or gibberish.** No flooding, copy-paste walls, repeated messages or random letters. Write something meaningful.",
  "**4. No self-promotion or ads.** No invite links to other servers, other clients, paid services or your own channels.",
  "**5. Official downloads only.** Atomic Client is only available from the official sources in <#DOWNLOADS>. Links and files from anywhere else are removed automatically. Staff will **never** ask for your password, token or account details.",
  "**6. Use the right channel.** Crashes and bugs: open a ticket in <#TICKET>. Ideas: <#IDEAS>. Questions: <#HELP>.",
  "**7. Tickets.** One open ticket per person. Give what is asked: game version, steps to reproduce, logs and screenshots. Do not ping staff to hurry up.",
  "**8. Cosmetics and ideas.** Read the pinned rules in the channel first. One idea or cosmetic per post. Only your own original work: no copied skins, no Mojang or brand textures, no other people's art without permission.",
  "**9. Creator and beta programmes.** Apply through the ticket channels only. Fake clips, fake accounts or work you do not own lead to removal from the programme.",
  "**10. Ownership and legal claims.** Open a Legal ticket and attach proof. False claims are treated as harassment.",
  "**11. Keep it clean.** No NSFW, gore, piracy, cheats, hacked clients or illegal content.",
  "**12. English in public channels.** So everyone can follow along and moderators can help.",
  "**13. No impersonation or ban evasion.** Never pretend to be staff or the Atomic Client team. Banned users may not come back with another account.",
  "**14. Follow Discord's Terms of Service and Community Guidelines.**",
  "**15. Automod punishments.** Warning first, then timeouts of 10 minutes, 1 hour and 24 hours, then a ban. Strikes count for 14 days.",
  "**16. Staff decisions are final.** If you disagree, open a ticket and stay polite.",
];

module.exports = {
  SLUG, COLOR, UA, OFFICIAL, ALLOWED_DOMAINS, TICKET_DOMAINS, ROLES, STAFF_ROLES, CAT, CH, IDEA_TAGS, TICKET_TYPES, RULES,
  RELAY_URL, CREATOR_COLOR, BETA_COLOR, COSMETIC_TAGS, COSMETIC_TYPE_TAGS, TICKET_CAT,
};
