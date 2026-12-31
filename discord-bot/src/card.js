// Player card (960x540 PNG) and the calls to the Atomic relay.
const path = require('path');
const { AttachmentBuilder, EmbedBuilder } = require('discord.js');
const { RELAY_URL, COLOR, UA } = require('./config');

const NAME_RE = /^[A-Za-z0-9_]{2,16}$/;
const ASSETS = path.join(__dirname, '..', 'assets');

// The image library is optional: if it fails to load, /card falls back to a text embed and the bot keeps running.
let canvas = null;
try {
  canvas = require('@napi-rs/canvas');
  for (const [file, family] of [['orbitron.ttf', 'Orbitron'], ['archivo-bold.ttf', 'ArchivoBold'], ['archivo-medium.ttf', 'Archivo']]) {
    canvas.GlobalFonts.registerFromPath(path.join(ASSETS, file), family);
  }
} catch (e) {
  console.error('Card images disabled:', e.message);
}

const get = (url) => fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(8000) });

// Relay calls of the Discord bot. They need the shared secret.
async function relayPost(route, body) {
  const secret = process.env.CREATOR_SECRET;
  if (!secret) throw new Error('CREATOR_SECRET not set on the bot');
  return fetch(`${RELAY_URL}${route}`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${secret}`, 'Content-Type': 'application/json', 'User-Agent': UA },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(8000),
  });
}

async function createLinkCode(id, tag) {
  const r = await relayPost('/api/link/start', { id, tag });
  if (!r.ok) throw new Error(`relay ${r.status}`);
  return (await r.json()).code;
}

// Minecraft name linked to this Discord user, or null.
async function linkedName(id) {
  const r = await relayPost('/api/link/lookup', { id });
  if (r.status === 404) return null;
  if (!r.ok) throw new Error(`relay ${r.status}`);
  return (await r.json()).name || null;
}

// Chat XP for a linked player. The relay enforces the minute gap and the daily limit.
const links = new Map(); // discordId -> {name, until}
const lastXp = new Map();
async function awardChatXp(discordId) {
  if (!process.env.CREATOR_SECRET) return;
  const now = Date.now();
  if (now - (lastXp.get(discordId) || 0) < 60e3) return;
  lastXp.set(discordId, now);
  let link = links.get(discordId);
  if (!link || link.until < now) {
    link = { name: await linkedName(discordId), until: now + 5 * 60e3 };
    links.set(discordId, link);
  }
  if (!link.name) return;
  await relayPost('/api/xp', { name: link.name, source: 'discord', amount: 15 + Math.floor(Math.random() * 11) });
}

// Relay level formula: level = 1 + floor(sqrt(xp / 25)). 500 XP per tier of the Atomic Journey, 100 tiers, no reset.
function progressOf(p) {
  const level = p.level || 1;
  const from = 25 * (level - 1) ** 2;
  const to = 25 * level ** 2;
  const clamp = (n) => Math.max(0, Math.min(1, n));
  return {
    level,
    into: Math.max(0, (p.xp || 0) - from),
    need: to - from,
    levelPart: clamp(((p.xp || 0) - from) / (to - from)),
    tier: p.tier || 0,
    tierPart: (p.tier || 0) >= 100 ? 1 : clamp(((p.seasonXp || 0) % 500) / 500),
  };
}

// Official Mojang services only: name -> uuid -> skin texture.
async function mojang(name) {
  const r = await get(`https://api.mojang.com/users/profiles/minecraft/${encodeURIComponent(name)}`);
  if (r.status === 404 || r.status === 204) return null;
  if (!r.ok) throw new Error(`Mojang ${r.status}`);
  const { id, name: real } = await r.json();
  const out = { name: real, skin: null, slim: false };
  try {
    const prof = await (await get(`https://sessionserver.mojang.com/session/minecraft/profile/${id}`)).json();
    const skin = JSON.parse(Buffer.from(prof.properties[0].value, 'base64').toString()).textures.SKIN;
    const png = await get(skin.url.replace(/^http:/, 'https:'));
    if (png.ok) out.skin = Buffer.from(await png.arrayBuffer());
    out.slim = skin.metadata?.model === 'slim';
  } catch { /* card without skin */ }
  return out;
}

// Front view of a skin texture, 16x32 pixels scaled by s. Old 64x32 skins mirror the right arm and leg.
function drawSkin(ctx, img, slim, x, y, s) {
  const arm = slim ? 3 : 4;
  const modern = img.height >= 64;
  const part = (sx, sy, w, h, dx, dy, mirror = false, grow = 0) => {
    ctx.save();
    ctx.translate(x + dx * s - grow, y + dy * s - grow);
    if (mirror) { ctx.translate(w * s + grow * 2, 0); ctx.scale(-1, 1); }
    ctx.drawImage(img, sx, sy, w, h, 0, 0, w * s + grow * 2, h * s + grow * 2);
    ctx.restore();
  };
  ctx.imageSmoothingEnabled = false;
  part(8, 8, 8, 8, 4, 0);
  part(20, 20, 8, 12, 4, 8);
  part(44, 20, arm, 12, 4 - arm, 8);
  part(4, 20, 4, 12, 4, 20);
  if (modern) {
    part(36, 52, arm, 12, 12, 8);
    part(20, 52, 4, 12, 8, 20);
  } else {
    part(44, 20, arm, 12, 12, 8, true);
    part(4, 20, 4, 12, 8, 20, true);
  }
  // Overlay layer, slightly bigger. Old skins only have the hat.
  const g = s * 0.25;
  // Legacy skins without any transparency in the hat area: the game ignores that hat, so do we.
  if (modern || hasHoles(img, 40, 8, 8, 8)) part(40, 8, 8, 8, 4, 0, false, g * 2);
  if (modern) {
    part(20, 36, 8, 12, 4, 8, false, g);
    part(44, 36, arm, 12, 4 - arm, 8, false, g);
    part(52, 52, arm, 12, 12, 8, false, g);
    part(4, 36, 4, 12, 4, 20, false, g);
    part(4, 52, 4, 12, 8, 20, false, g);
  }
  ctx.imageSmoothingEnabled = true;
}

function hasHoles(img, sx, sy, w, h) {
  const c = canvas.createCanvas(w, h);
  const ctx = c.getContext('2d');
  ctx.drawImage(img, sx, sy, w, h, 0, 0, w, h);
  return ctx.getImageData(0, 0, w, h).data.some((v, i) => i % 4 === 3 && v < 128);
}

// Sets the biggest font size (down to 14) at which the text fits.
function fit(ctx, text, family, size, max) {
  for (; size > 14; size -= 2) {
    ctx.font = `${size}px ${family}`;
    if (ctx.measureText(text).width <= max) return;
  }
  ctx.font = `14px ${family}`;
}

function box(ctx, x, y, w, h, fill, stroke) {
  ctx.beginPath();
  ctx.roundRect(x, y, w, h, Math.min(14, h / 2));
  ctx.fillStyle = fill;
  ctx.fill();
  if (stroke) { ctx.strokeStyle = stroke; ctx.lineWidth = 2; ctx.stroke(); }
}

let background = null;
const PANEL = 'rgba(10,14,28,0.80)';
const EDGE = 'rgba(255,255,255,0.12)';

// data: { name, rank, level, xp, tier, seasonXp, season, premium, discord, tiktok }
async function renderCard(data, skin, slim) {
  const c = canvas.createCanvas(960, 540);
  const ctx = c.getContext('2d');
  const accent = data.tiktok ? '#FF9F4A' : '#00C8FF';
  background ??= await canvas.loadImage(path.join(ASSETS, 'card-bg.png')).catch(() => null);
  ctx.fillStyle = '#0b0f1a';
  ctx.fillRect(0, 0, 960, 540);
  if (background) ctx.drawImage(background, 0, 0, 960, 540);
  ctx.fillStyle = 'rgba(6,9,18,0.62)';
  ctx.fillRect(0, 0, 960, 540);

  ctx.strokeStyle = accent;
  ctx.lineWidth = 4;
  ctx.beginPath();
  ctx.roundRect(10, 10, 940, 520, 22);
  ctx.stroke();

  box(ctx, 32, 32, 280, 476, PANEL, EDGE);
  const glow = ctx.createRadialGradient(172, 270, 10, 172, 270, 220);
  glow.addColorStop(0, `${accent}55`);
  glow.addColorStop(1, `${accent}00`);
  ctx.fillStyle = glow;
  ctx.fillRect(32, 32, 280, 476);
  const img = skin ? await canvas.loadImage(skin).catch(() => null) : null;
  if (img) drawSkin(ctx, img, slim, 76, 78, 12);
  else {
    ctx.fillStyle = '#ffffff66';
    ctx.font = '22px Archivo';
    ctx.textAlign = 'center';
    ctx.fillText('No skin', 172, 275);
    ctx.textAlign = 'left';
  }

  const X = 344;
  const W = 584;
  ctx.fillStyle = accent;
  ctx.font = '18px Orbitron';
  ctx.fillText('ATOMIC CLIENT  ·  PLAYER CARD', X, 66);
  ctx.fillStyle = '#ffffff';
  fit(ctx, data.name, 'Orbitron', 58, W);
  ctx.fillText(data.name, X, 132);

  let cx = X;
  const chip = (text, color) => {
    ctx.font = '19px ArchivoBold';
    const w = ctx.measureText(text).width + 30;
    if (cx + w > X + W) return;
    box(ctx, cx, 152, w, 36, `${color}2e`, color);
    ctx.fillStyle = color;
    ctx.fillText(text, cx + 15, 177);
    cx += w + 10;
  };
  chip(data.rank || 'Player', accent);
  if (data.premium) chip('Premium Pass', '#FFD75A');
  if (data.tiktok) chip(`TikTok @${data.tiktok}`, '#FF9F4A');

  const p = progressOf(data);
  const panel = (y, title, value, note, part) => {
    box(ctx, X, y, W, 104, PANEL, EDGE);
    ctx.fillStyle = '#9fb0c8';
    ctx.font = '18px Archivo';
    ctx.fillText(title, X + 22, y + 30);
    ctx.textAlign = 'right';
    ctx.fillText(note, X + W - 22, y + 30);
    ctx.textAlign = 'left';
    ctx.fillStyle = '#ffffff';
    ctx.font = '32px Orbitron';
    ctx.fillText(value, X + 22, y + 68);
    box(ctx, X + 22, y + 80, W - 44, 14, 'rgba(255,255,255,0.10)');
    if (part > 0) box(ctx, X + 22, y + 80, Math.max(14, (W - 44) * part), 14, accent);
  };
  panel(210, 'LEVEL', String(p.level), `${p.into} / ${p.need} XP`, p.levelPart);
  panel(330, 'ATOMIC JOURNEY', `Tier ${p.tier}`, data.prestige ? `${data.prestige} ${data.prestige === 1 ? 'star' : 'stars'}` : `${p.tier} of 100`, p.tierPart);

  ctx.fillStyle = '#9fb0c8';
  const who = data.discord ? `Discord: ${data.discord}` : 'Discord not linked  ·  use /link';
  fit(ctx, who, 'Archivo', 18, 360);
  ctx.fillText(who, X, 488);
  ctx.font = '18px Archivo';
  ctx.textAlign = 'right';
  ctx.fillText('dsc.gg/atomic-client', X + W, 488);
  ctx.textAlign = 'left';

  return c.toBuffer('image/png');
}

async function buildCard(raw) {
  const typed = raw.trim();
  if (!NAME_RE.test(typed)) return { content: 'Minecraft name must be 2 to 16 characters: letters, digits or underscore.' };
  let account;
  try {
    account = await mojang(typed);
    if (!account) return { content: `There is no Minecraft player called **${typed}**.` };
  } catch {
    account = { name: typed, skin: null, slim: false };
  }
  let player;
  let tiktok = null;
  try {
    const res = await get(`${RELAY_URL}/api/player/${encodeURIComponent(account.name)}`);
    if (!res.ok) return { content: `Relay error ${res.status}.` };
    player = (await res.json())[0];
    if (!player) return { content: `No Atomic data for **${account.name}** yet.` };
    const creators = await get(`${RELAY_URL}/api/creators`).then((r) => (r.ok ? r.json() : {})).catch(() => ({}));
    tiktok = Object.entries(creators).find(([n]) => n.toLowerCase() === account.name.toLowerCase())?.[1] || null;
  } catch (e) {
    return { content: `Atomic relay not reachable: ${e.message}` };
  }
  const data = { ...player, name: account.name, tiktok, rank: tiktok ? 'Creator' : 'Player' };

  if (canvas) {
    try {
      const png = await renderCard(data, account.skin, account.slim);
      return { files: [new AttachmentBuilder(png, { name: `card-${account.name}.png` })] };
    } catch (e) {
      console.error('Card render failed:', e.message);
    }
  }
  const p = progressOf(data);
  return {
    embeds: [new EmbedBuilder().setColor(COLOR).setTitle(data.name).addFields(
      { name: 'Rank', value: data.rank, inline: true },
      { name: 'Level', value: String(p.level), inline: true },
      { name: 'Atomic Journey', value: `Tier ${p.tier} of 100`, inline: true },
    )],
  };
}

module.exports = { buildCard, createLinkCode, linkedName, awardChatXp, renderCard, progressOf, NAME_RE };
