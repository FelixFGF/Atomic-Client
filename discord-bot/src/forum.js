// Forum posts (ideas, cosmetics): one status tag at a time, set by the bot or by /status. Other status tags get removed.
const { CH } = require('./config');
const { loadState, saveState } = require('./util');
const moderation = require('./moderation');

// only: list and set just posts with one of these tags. exclude: skip posts with one of these tags.
const FORUMS = {
  cosmetics: { channel: CH.cosmetics, set: 'In review', only: ['Accepted'], title: 'Accepted cosmetics' },
  ideas: { channel: CH.ideas, set: 'Under Review', exclude: ['Implemented', 'Declined'], title: 'Idea posts' },
};
const keyOf = (forum) => Object.keys(FORUMS).find((k) => FORUMS[k].channel === forum?.name);
const modIds = (forum) => new Set(forum.availableTags.filter((x) => x.moderated).map((x) => x.id));
const nameOf = (forum, id) => forum.availableTags.find((x) => x.id === id)?.name;

// Pure: moderated tag ids to remove. Only the allowed status may stay.
function badTagIds(applied, moderated, allowedId) {
  return applied.filter((id) => moderated.has(id) && id !== allowedId);
}

// Sets the one status tag. Non-status tags (type, topic) stay.
async function setStatus(thread, name) {
  const forum = thread.parent;
  const tag = forum.availableTags.find((x) => x.name.toLowerCase() === name.toLowerCase());
  if (!tag) throw new Error(`no tag "${name}" in #${forum.name}`);
  const st = loadState();
  st.postStatus = { ...st.postStatus, [thread.id]: tag.name };
  saveState(st);
  const keep = thread.appliedTags.filter((id) => !modIds(forum).has(id));
  if (thread.archived) await thread.setArchived(false);
  await thread.setAppliedTags([...keep, tag.id]);
}

// Removes every status tag the bot or /status did not set.
async function guard(thread) {
  const forum = thread.parent;
  if (!forum || !keyOf(forum) || thread.ownerId === thread.client.user.id) return;
  const allowedName = loadState().postStatus?.[thread.id];
  const allowedId = forum.availableTags.find((x) => x.name === allowedName)?.id;
  const bad = badTagIds(thread.appliedTags, modIds(forum), allowedId);
  if (!bad.length) return;
  if (thread.archived) await thread.setArchived(false);
  await thread.setAppliedTags(thread.appliedTags.filter((id) => !bad.includes(id)));
}

async function allThreads(forum) {
  const out = new Map();
  for (const t of (await forum.threads.fetchActive()).threads.values()) out.set(t.id, t);
  const arch = await forum.threads.fetchArchived({ fetchAll: true }).catch(() => null);
  for (const t of arch?.threads?.values() ?? []) out.set(t.id, t);
  return [...out.values()].filter((t) => t.ownerId !== forum.client.user.id);
}

// Lists the matching posts in the HTML and sets their status. Flagged text is listed but not changed.
async function listAndSet(guild, key) {
  const cfg = FORUMS[key];
  const forum = guild.channels.cache.find((c) => c.name === cfg.channel);
  if (!forum) throw new Error(`#${cfg.channel} missing`);
  const reports = [];
  let set = 0;
  let skipped = 0;
  for (const t of await allThreads(forum)) {
    const names = t.appliedTags.map((id) => nameOf(forum, id)).filter(Boolean);
    if (cfg.only && !names.some((n) => cfg.only.includes(n))) continue;
    if (cfg.exclude && names.some((n) => cfg.exclude.includes(n))) continue;
    const msgs = [...(await t.messages.fetch({ limit: 100 })).values()].reverse();
    const flag = moderation.check(`${t.name}\n${msgs[0]?.content ?? ''}`);
    reports.push({
      title: t.name, type: (flag ? `FLAGGED (${flag}) ` : '') + (names.join(', ') || 'no status tag'), reporter: t.ownerId, created: t.createdAt,
      items: msgs.map((m) => ({
        who: m.author.bot ? 'Atomic Client Bot' : m.author.tag,
        time: m.createdAt,
        text: m.content || '',
        files: m.attachments.map((a) => ({ name: a.name, url: a.url, type: a.contentType || '', size: a.size })),
      })).filter((x) => x.text || x.files.length),
    });
    if (flag) { skipped++; continue; }
    await setStatus(t, cfg.set);
    set++;
  }
  return { reports, total: reports.length, set, skipped, cfg };
}

// Renames a tag in the cosmetics forum. Keeps the tag id, so posts keep it. No-op when nothing to rename.
async function renameTag(guild, from, to) {
  const forum = guild.channels.cache.find((c) => c.name === FORUMS.cosmetics.channel);
  if (!forum || !forum.availableTags.some((t) => t.name === from)) return;
  await forum.setAvailableTags(forum.availableTags.map((t) => (t.name === from ? { ...t, name: to } : t)));
}

module.exports = { FORUMS, keyOf, badTagIds, setStatus, guard, listAndSet, renameTag };
