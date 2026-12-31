const { EmbedBuilder } = require('discord.js');
const { CH, ROLES, BETA_COLOR, RELAY_URL } = require('./config');
const { loadState, saveState, findChannel, findRole, botLog } = require('./util');

// Newest build link and version from a message.
function parseBuild(text) {
  const link = text.match(/https?:\/\/\S+/)?.[0];
  if (!link) return null;
  const version = text.match(/\b\d+\.\d+\.\d+[\w.+-]*/)?.[0] ?? 'unknown version';
  return { link, version };
}

// The latest build, as Accept and the client see it.
const latest = () => loadState().latest ?? null;

// The owner posts "<version> <link>" in #beta-builds. Each new message becomes the latest build and is posted to #beta-news once.
// The first run only records the current message, so old builds are not reposted.
async function checkBuilds(guild) {
  const src = findChannel(guild, CH.betaBuilds);
  const dst = findChannel(guild, CH.betaNews);
  if (!src || !dst) return;
  const msg = [...(await src.messages.fetch({ limit: 10 })).values()].find((m) => !m.author.bot);
  if (!msg) return;
  const st = loadState();
  if (st.betaBuildId === undefined) { st.betaBuildId = msg.id; return saveState(st); }
  if (st.betaBuildId === msg.id) return;
  st.betaBuildId = msg.id;

  const b = parseBuild(msg.content);
  if (!b) { saveState(st); return botLog(guild, `beta: no download link in ${msg.url}`); }
  st.latest = b;
  saveState(st);
  await publishRelay(b);

  const role = findRole(guild, ROLES.beta);
  const tickets = findChannel(guild, CH.ticket) ?? 'the ticket channel';
  await dst.send({
    content: role ? `${role}` : undefined,
    embeds: [new EmbedBuilder().setColor(BETA_COLOR).setTitle(`🧪 Atomic Client Beta ${b.version}`)
      .setDescription(`A new beta build is out.\n\n**Download:** ${b.link}\n\nThank you for testing. Report bugs in ${tickets}.`)
      .setTimestamp()],
    allowedMentions: { roles: role ? [role.id] : [] },
  });
}

// The client reads the same build from the relay during the beta.
async function publishRelay(b) {
  const secret = process.env.CREATOR_SECRET;
  if (!secret) return;
  await fetch(`${RELAY_URL}/api/beta-build`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${secret}`, 'Content-Type': 'application/json' },
    body: JSON.stringify(b),
  }).then((r) => { if (r.status !== 200) console.error('beta-build relay:', r.status); })
    .catch((e) => console.error('beta-build relay:', e.message));
}

// Checks every 10 minutes, and once shortly after start. A new message in #beta-builds is handled at once from index.js.
function start(client) {
  const run = () => client.guilds.cache.forEach((g) => checkBuilds(g).catch((e) => console.error('beta:', e.message)));
  setTimeout(run, 20000);
  setInterval(run, 10 * 60 * 1000);
}

// The build the owner hands out in the Accept popup: stored and pushed to the relay, same as a post in #beta-builds.
async function setLatest(b) {
  const st = loadState();
  st.latest = b;
  saveState(st);
  await publishRelay(b);
}

module.exports = { parseBuild, checkBuilds, latest, setLatest, start };
