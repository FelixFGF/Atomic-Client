/**
 * Shared screenshots and short videos. Each is kept for two days in one Durable Object with SQLite and then deleted.
 * Uploading needs a ticket, which only an account that proved itself at the relay gets.
 */
const KEEP = 48 * 3600e3, MAX = 4 << 20, MAX_VIDEO = 20 << 20, VIDEOS_PER_DAY = 5, CHUNK = 1 << 20, PER_HOUR = 20, ALL = 700 << 20, ALL_VIDEOS = 400 << 20; // 1 GB fits into one object of the free plan
const TICKET = /^[0-9a-f]{32}$/, ID = /^[A-Za-z0-9]{12}$/;
const LETTERS = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789';

/** JPEG, PNG or MP4 by its first bytes, whatever the sender says. */
export const kind = b => b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff ? 'image/jpeg' : b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47 ? 'image/png' : String.fromCharCode(...b.subarray(4, 8)) === 'ftyp' ? 'video/mp4' : null;

function name() {
	let s = '';
	while (s.length < 12) for (const b of crypto.getRandomValues(new Uint8Array(24))) if (b < 228 && s.length < 12) s += LETTERS[b % 57];
	return s;
}

export class Pictures {
	constructor(state) {
		this.storage = state.storage;
		this.sql = state.storage.sql;
		this.sql.exec('CREATE TABLE IF NOT EXISTS pic (id TEXT PRIMARY KEY, who TEXT, at INTEGER, size INTEGER, type TEXT)');
		this.sql.exec('CREATE TABLE IF NOT EXISTS part (id TEXT, n INTEGER, data BLOB, PRIMARY KEY (id, n))');
		this.sql.exec('CREATE TABLE IF NOT EXISTS up (who TEXT, at INTEGER)'); // counted apart from the pictures, deleting one gives nothing back
		this.sql.exec('CREATE TABLE IF NOT EXISTS vup (who TEXT, at INTEGER)');
		this.sql.exec('CREATE TABLE IF NOT EXISTS ticket (id TEXT PRIMARY KEY, who TEXT, at INTEGER)');
	}

	clean(now = Date.now()) {
		for (const { id } of this.sql.exec('SELECT id FROM pic WHERE at < ?', now - KEEP).toArray()) this.drop(id);
		this.sql.exec('DELETE FROM ticket WHERE at < ?', now - 120e3);
		this.sql.exec('DELETE FROM up WHERE at < ?', now - 3600e3);
		this.sql.exec('DELETE FROM vup WHERE at < ?', now - 86400e3);
	}

	drop(id) {
		this.sql.exec('DELETE FROM part WHERE id = ?', id);
		this.sql.exec('DELETE FROM pic WHERE id = ?', id);
	}

	async alarm() {
		this.clean();
		const next = this.sql.exec('SELECT MIN(at) AS at FROM pic').one().at;
		if (next) await this.storage.setAlarm(Math.max(Date.now() + 60e3, next + KEEP + 1000));
	}

	/** Only the relay and the worker reach this object, never the internet directly. */
	async fetch(request) {
		const url = new URL(request.url), [, what, id] = url.pathname.split('/'), now = Date.now();
		if (what === 'ticket') { // who: fingerprint of the account
			this.clean(now);
			if (this.sql.exec('SELECT COUNT(*) AS n FROM up WHERE who = ? AND at > ?', id, now - 3600e3).one().n >= PER_HOUR) return new Response('many', { status: 429 });
			const t = [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('');
			this.sql.exec('INSERT INTO ticket VALUES (?, ?, ?)', t, id, now);
			return new Response(t);
		}
		if (what === 'put') {
			const t = TICKET.test(id) ? this.sql.exec('SELECT who FROM ticket WHERE id = ? AND at > ?', id, now - 120e3).toArray()[0] : null;
			if (!t) return new Response('ticket', { status: 403 });
			this.sql.exec('DELETE FROM ticket WHERE id = ?', id); // works once
			const b = new Uint8Array(await request.arrayBuffer()), type = kind(b);
			const video = type === 'video/mp4';
			if (!type || b.length > (video ? MAX_VIDEO : MAX)) return new Response('picture', { status: 415 });
			if (video && this.sql.exec('SELECT COUNT(*) AS n FROM vup WHERE who = ? AND at > ?', t.who, now - 86400e3).one().n >= VIDEOS_PER_DAY) return new Response('day', { status: 429 });
			if ((this.sql.exec('SELECT SUM(size) AS n FROM pic').one().n ?? 0) + b.length > ALL) return new Response('full', { status: 507 });
			if (video && (this.sql.exec("SELECT SUM(size) AS n FROM pic WHERE type = 'video/mp4'").one().n ?? 0) + b.length > ALL_VIDEOS) return new Response('full', { status: 507 }); // pictures keep their room
			const pic = name();
			this.storage.transactionSync(() => {
				this.sql.exec('INSERT INTO up VALUES (?, ?)', t.who, now);
				if (video) this.sql.exec('INSERT INTO vup VALUES (?, ?)', t.who, now);
				this.sql.exec('INSERT INTO pic VALUES (?, ?, ?, ?, ?)', pic, t.who, now, b.length, type);
				for (let i = 0; i * CHUNK < b.length; i++) this.sql.exec('INSERT INTO part VALUES (?, ?, ?)', pic, i, b.slice(i * CHUNK, (i + 1) * CHUNK).buffer);
			});
			if (await this.storage.getAlarm() === null) await this.storage.setAlarm(now + KEEP + 1000);
			return new Response(pic);
		}
		if (what === 'drop') { // the one who shared it, or the maker of the client
			const who = url.searchParams.get('who');
			if (ID.test(id) && (who === 'owner' || this.sql.exec('SELECT id FROM pic WHERE id = ? AND who = ?', id, who).toArray().length)) this.drop(id);
			return new Response('ok');
		}
		const pic = ID.test(id ?? '') ? this.sql.exec('SELECT * FROM pic WHERE id = ? AND at > ?', id, now - KEEP).toArray()[0] : null;
		if (!pic) return new Response(null, { status: 404 });
		if (what === 'info') return Response.json({ at: pic.at, type: pic.type });
		const all = new Uint8Array(pic.size);
		let o = 0;
		for (const r of this.sql.exec('SELECT data FROM part WHERE id = ? ORDER BY n', id)) {
			all.set(new Uint8Array(r.data), o);
			o += r.data.byteLength;
		}
		return new Response(all, { headers: { 'Content-Type': pic.type, 'X-Until': String(pic.at + KEEP) } });
	}
}

const HEAD = { 'X-Content-Type-Options': 'nosniff', 'Referrer-Policy': 'no-referrer', 'X-Frame-Options': 'DENY', 'Content-Security-Policy': "default-src 'none'; img-src 'self'; media-src 'self'; style-src 'self'; font-src 'self'; base-uri 'none'; form-action 'none'" };
const WORDS = {
	en: { title: 'Screenshot from Atomic Client', gone: 'This picture is gone', goneText: 'Shared screenshots are deleted after 2 days.', kept: 'Deleted after 2 days.', get: 'Download Atomic Client', taken: 'Taken with Atomic Client', free: 'Free for Minecraft 1.21.11, no cheats.', full: 'Open full size', pitch: 'Taken with Atomic Client', text: 'Skies, reflections, wings, emotes, lyrics in the air and a HUD you arrange yourself. Free for Minecraft 1.21.11 with Fabric, and no cheats.' },
};
const DOWNLOAD = 'https://modrinth.com/project/atomic-client'; // the only place to download

/** Video players ask for pieces of the file, Safari plays nothing without that. */
async function ranged(request, response) {
	const m = /^bytes=(\d+)-(\d*)$/.exec(request.headers.get('Range') ?? '');
	if (!m) return response;
	const all = await response.arrayBuffer(), from = Number(m[1]), to = Math.min(all.byteLength - 1, m[2] ? Number(m[2]) : Infinity);
	const headers = new Headers(response.headers);
	headers.set('Accept-Ranges', 'bytes');
	if (from > to) return new Response(null, { status: 416, headers: { 'Content-Range': 'bytes */' + all.byteLength } });
	headers.set('Content-Range', `bytes ${from}-${to}/${all.byteLength}`);
	return new Response(all.slice(from, to + 1), { status: 206, headers });
}

function page(lang, origin, id, video) {
	const w = WORDS[lang], main = id
		? `${video ? `<video class="shot" controls playsinline preload="metadata" src="/i/${id}"></video>` : `<img class="shot" src="/i/${id}" alt="${w.title}">`}<div class="under"><span>${w.kept}</span><a href="/i/${id}">${w.full}</a></div>`
		: `<h1>${w.gone}</h1><p>${w.goneText}</p>`;
	return `<!DOCTYPE html><html lang="${lang}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><meta name="robots" content="noindex"><title>${w.title}</title><link rel="icon" href="/icon.png"><link rel="stylesheet" href="/style.css">`
		+ (id ? `<meta property="og:title" content="${w.title}"><meta property="og:description" content="${w.kept}"><meta property="og:image" content="${origin}/i/${id}"><meta name="twitter:card" content="summary_large_image"><meta name="theme-color" content="#00C8FF">` : '')
		+ (id ? `</head><body class="view"><main>${main}</main><footer class="credit"><a class="brand" href="/"><img src="/icon.png" alt="">${w.taken}</a><span>${w.free}</span><a href="${DOWNLOAD}">${w.get}</a></footer></body></html>` : '')
		+ (id ? '' : `</head><body><header class="bar"><a class="brand" href="/"><img src="/icon.png" alt="">Atomic Client</a><a class="get" href="${DOWNLOAD}">${w.get}</a></header><main>${main}<section class="pitch"><div><h2>${w.pitch}</h2><p>${w.text}</p><a class="get" href="${DOWNLOAD}">${w.get}</a></div><img src="/shots/menu.jpg" alt="" loading="lazy"></section></main><footer>Atomic Client. Not affiliated with Mojang or Microsoft.</footer></body></html>`);
}

/** Everything that is not the line of a client. */
export async function web(request, env, context) {
	const url = new URL(request.url), [, what, id] = url.pathname.split('/'), store = () => env.PICTURES.get(env.PICTURES.idFromName('all'));
	if (what === 'up' && request.method === 'POST') {
		if (request.headers.has('Origin') || Number(request.headers.get('Content-Length') ?? MAX_VIDEO + 1) > MAX_VIDEO) return new Response(null, { status: 400 });
		const r = await store().fetch('https://pictures/put/' + id, { method: 'POST', body: await request.arrayBuffer() });
		return new Response(r.ok ? url.origin + '/p/' + await r.text() : await r.text(), { status: r.status });
	}
	if (request.method !== 'GET' && request.method !== 'HEAD') return new Response(null, { status: 405 });
	if (what === 'i') {
		const cache = globalThis.caches?.default, key = new Request(url.origin + '/i/' + id), hit = await cache?.match(key);
		if (hit) return ranged(request, hit);
		const r = await store().fetch('https://pictures/get/' + id);
		if (!r.ok) return new Response(null, { status: 404 });
		const left = Math.max(0, Math.floor((Number(r.headers.get('X-Until')) - Date.now()) / 1000)), out = new Response(r.body, { headers: { ...HEAD, 'Content-Type': r.headers.get('Content-Type'), 'Cache-Control': 'public, max-age=' + Math.min(left, 3600) } });
		if (cache) context.waitUntil(cache.put(key, out.clone()));
		return ranged(request, out);
	}
	if (what === 'p') {
		const r = await store().fetch('https://pictures/info/' + id), lang = 'en';
		return new Response(page(lang, url.origin, r.ok ? id : null, r.ok && (await r.json()).type === 'video/mp4'), { status: r.ok ? 200 : 404, headers: { ...HEAD, 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' } });
	}
	return env.ASSETS.fetch(request);
}
