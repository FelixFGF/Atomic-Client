/**
 * Atomic relay for the free plan of Cloudflare Workers. Same protocol as the Java relay next to it.
 * One Durable Object holds everything in memory while people are connected. Nothing is logged. Stored are: fingerprints of official jars, the list of ranks
 * the maker of the client gives away by hand (account id, name and rank), the friend list and open requests of every account
 * (so they are the same on every PC), and for the number of players one fingerprint per account, made with a secret key
 * that stays here. The stored lists are filed under that fingerprint.
 * Worlds and files run through it encrypted from end to end, the relay cannot read them.
 */
import { prove, official } from './proof.js';
import { RELEASES } from './releases.js';
import { web } from './pictures.js';
import { OWNER_NAME, questAward, adminSet, award, betaKind, blank, claim, view } from './progress.js';
export { Pictures } from './pictures.js';

const MAX_USERS = 2000, MAX_MESSAGE = 16384, MAX_SEEN = 250, PER_SECOND = 60, ASKS = 8, MAX_FRIENDS = 250, FLOOD = 2000, MAX_PIPES = 200, MAX_CHUNK = 1 << 20;
const NOTES = new Set(['world', 'knock', 'offer', 'msg', 'came', 'cars']); // msg: chat between friends, passed on and never stored
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
const secret = n => hex(crypto.getRandomValues(new Uint8Array(n)));
const ids = (s, max) => s.split(',').filter(x => UUID.test(x)).slice(0, max).map(x => x.toLowerCase());
const emote = s => s.split(';')[8] ?? '';
const CIRCLE = 8, CARS = 8, CAR_RATE = 12, CAR_VIEWERS = 40; // people in one emote; cars of one player, their updates a second and who gets them
const CAR = /^c2;\d{1,3};[a-z0-9]{1,12}(;-?\d{1,9}(\.\d{1,3})?){17};(\w{0,16});(\w{1,16});\w{0,16}$/; // the text of CarState.java: 17 numbers, driver, owner, dimension
const PAIRS = new Set(['high_five', 'fist_bump', 'handshake', 'high_ten', 'hug']); // emotes for two
const OWNER = 9, MAX_RANKS = 1000;
// beta capes: which kind of tester may wear them. The Owner cape is in NEEDS: rank 9 exists only for the first account that proved the owner name.
const BETA_CAPES = { 'Beta Tester': ['closed', 'public'], 'Closed Beta': ['closed'], 'Public Beta': ['public'] };
// things that belong to a rank, a higher rank may wear the things of the lower ones. Nothing else depends on ranks.
const NEEDS = { Owner: OWNER, Developer: OWNER, Media: 5, Creator: 5, 'Co-Creator': 4, 'Idea bulb': 4, Nucleus: 3, 'Nucleus orbit': 3, VIP: 2, 'VIP crown': 2, Supporter: 1, 'Supporter spark': 1 };

/** Where a beta build may lie. The client checks the same list before it opens anything. */
const BUILD = /^https:\/\/(atomic-relay\.felixfgf-live\.workers\.dev|atomic-mc\.netlify\.app|modrinth\.com\/(project|mod)\/atomic-client|dsc\.gg\/atomic-client)(\/[\w.~+/-]*)?$/;

export default {
	async fetch(request, env, context) {
		// the Discord bot of the maker hands out the Creator rank; only with the secret that lives in the worker settings
		const path = new URL(request.url).pathname, hub = () => env.HUB.get(env.HUB.idFromName('hub'));
		if (path.startsWith('/internal/')) return new Response(null, { status: 404 }); // the hub's own routes are not for the internet
		if (request.method === 'POST' && path === '/api/link/confirm') { // the player types the code from Discord; the hub limits the tries per address
			return hub().fetch(new Request('https://hub/internal/link/confirm', { method: 'POST', body: (await request.text()).slice(0, 200), headers: { 'x-ip': request.headers.get('CF-Connecting-IP') ?? '' } }));
		}
		if (request.method === 'POST' && ['start', 'lookup', 'remove'].includes(path.slice(10)) && path.startsWith('/api/link/')) { // the Discord bot only
			const given = new TextEncoder().encode(request.headers.get('authorization') ?? ''), want = new TextEncoder().encode('Bearer ' + (env.CREATOR_SECRET ?? ''));
			if (!env.CREATOR_SECRET || given.length !== want.length || !crypto.subtle.timingSafeEqual(given, want)) return new Response(null, { status: 401 });
			return hub().fetch(new Request('https://hub/internal/link/' + path.slice(10), { method: 'POST', body: (await request.text()).slice(0, 200), headers: { 'x-internal': env.CREATOR_SECRET } }));
		}
		if (request.method === 'GET' && (path === '/api/players' || path.startsWith('/api/player/'))) {
			const names = path === '/api/players' ? new URL(request.url).searchParams.get('names') ?? '' : decodeURIComponent(path.slice(12));
			const res = await hub().fetch(new Request('https://hub/internal/players?names=' + encodeURIComponent(names.slice(0, 700))));
			if (names !== OWNER_NAME || !res.ok) return res;
			return new Response(JSON.stringify((await res.json()).map(p => ({ ...p, owner: true }))), res); // here and not only in the hub: that keeps its old code for a while after a deploy
		}
		if (request.method === 'POST' && (path === '/api/xp' || path === '/api/premium' || path === '/api/beta')) {
			const given = new TextEncoder().encode(request.headers.get('authorization') ?? ''), want = new TextEncoder().encode('Bearer ' + (env.CREATOR_SECRET ?? ''));
			if (!env.CREATOR_SECRET || given.length !== want.length || !crypto.subtle.timingSafeEqual(given, want)) return new Response(null, { status: 401 });
			return hub().fetch(new Request('https://hub/internal/' + path.slice(5), { method: 'POST', body: (await request.text()).slice(0, 200), headers: { 'x-internal': env.CREATOR_SECRET } }));
		}
		if (path === '/api/beta-build') { // the newest beta build: everybody reads it, only the bot sets it
			if (request.method === 'GET') return hub().fetch(new Request('https://hub/internal/beta-build'));
			if (request.method !== 'POST') return new Response(null, { status: 405 });
			const given = new TextEncoder().encode(request.headers.get('authorization') ?? ''), want = new TextEncoder().encode('Bearer ' + (env.CREATOR_SECRET ?? ''));
			if (!env.CREATOR_SECRET || given.length !== want.length || !crypto.subtle.timingSafeEqual(given, want)) return new Response(null, { status: 401 });
			return hub().fetch(new Request('https://hub/internal/beta-build', { method: 'POST', body: (await request.text()).slice(0, 500), headers: { 'x-internal': env.CREATOR_SECRET } }));
		}
		if (request.method === 'GET' && new URL(request.url).pathname === '/api/creators') return env.HUB.get(env.HUB.idFromName('hub')).fetch(new Request('https://hub/internal/creators'));
		if (request.method === 'POST' && new URL(request.url).pathname === '/api/creator') {
			const given = new TextEncoder().encode(request.headers.get('authorization') ?? ''), want = new TextEncoder().encode('Bearer ' + (env.CREATOR_SECRET ?? ''));
			if (!env.CREATOR_SECRET || given.length !== want.length || !crypto.subtle.timingSafeEqual(given, want)) return new Response(null, { status: 401 });
			return env.HUB.get(env.HUB.idFromName('hub')).fetch(new Request('https://hub/internal/creator', { method: 'POST', body: (await request.text()).slice(0, 200), headers: { 'x-internal': env.CREATOR_SECRET } }));
		}
		if (request.headers.get('Upgrade')?.toLowerCase() !== 'websocket') return web(request, env, context);
		// browsers always send an origin, the client never does: no web page may talk to the relay
		if (request.headers.has('Origin')) return new Response(null, { status: 400 });
		return env.HUB.get(env.HUB.idFromName('hub')).fetch(request);
	},
};

export class Hub {
	constructor(state, env) {
		this.check = env.LOGIN !== 'off'; // off only in the local test
		this.env = env;
		this.users = new Map();
		this.lines = new Map(); // one-time keys for a direct line between two friends
		this.waiting = new Map(); // address -> connections that have not logged in yet, only a number in memory
		this.pipes = 0;
		this.storage = state.storage;
		this.ranks = new Map(); // account id, or '?' + name in small letters until that account comes online
		this.owner = null;
		this.total = 0; // accounts that ever connected
		this.builds = []; // fingerprints of official jars, learned from the maker's own game
		this.key = null;
		this.telling = false;
		state.blockConcurrencyWhile(async () => {
			this.owner = await this.storage.get('owner') ?? null;
			this.ranks = await this.storage.get('ranks') ?? new Map();
			this.progress = await this.storage.get('progress') ?? new Map(); // lowercase name -> XP record, see progress.js
			this.total = await this.storage.get('total') ?? 0;
			this.builds = await this.storage.get('builds') ?? [];
			this.key = await this.storage.get('key') ?? null;
			if (!this.key) await this.storage.put('key', this.key = secret(32));
		});
	}

	/** Fingerprint of an account, nobody without the key can turn it back. */
	async mark(id) {
		const e = new TextEncoder(), k = await crypto.subtle.importKey('raw', e.encode(this.key), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
		return hex(await crypto.subtle.sign('HMAC', k, e.encode(id))).slice(0, 32);
	}

	/** Counts an account once. */
	async met(id) {
		const mark = 'p:' + await this.mark(id);
		await this.storage.transaction(async t => {
			if (await t.get(mark)) return;
			const total = (await t.get('total') ?? 0) + 1;
			await t.put({ [mark]: 1, total });
			this.total = total;
		});
		this.tellCount();
	}

	/** Tells everybody the two numbers, at most every five seconds. */
	tellCount() {
		if (this.telling) return;
		this.telling = true;
		setTimeout(() => {
			this.telling = false;
			for (const u of [...this.users.values()]) u.send('COUNT', this.users.size, this.total);
		}, 5000);
	}

	/** The account that first proves the name of the maker is the owner for good, a later owner of that name is not. */
	rank(id, name) {
		if (name === OWNER_NAME && !this.owner) this.storage.put('owner', this.owner = id);
		if (id === this.owner) return OWNER;
		const waiting = this.ranks.get('?' + name.toLowerCase());
		if (waiting) {
			this.ranks.delete('?' + name.toLowerCase());
			this.ranks.set(id, { ...waiting, name });
			this.storage.put('ranks', this.ranks);
		}
		return this.ranks.get(id)?.rank ?? 0;
	}

	/** XP record of a player, made when asked for. At most 20000 players are kept. */
	/** Links a Discord account to a game name: the bot asks for a code, the player types it in the game. Codes live in memory for ten minutes. */
	async link(op, request) {
		const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json' } });
		let b;
		try { b = JSON.parse(await request.text()); } catch { return json({ ok: false }, 400); }
		const now = Date.now();
		this.codes ??= new Map();
		this.tries ??= new Map();
		const ownerOf = id => { for (const p of this.progress.values()) if (p.discordId === id) return p; return null; };
		if (op === 'confirm') {
			const ip = request.headers.get('x-ip') ?? '', t = (this.tries.get(ip) ?? []).filter(x => now - x < 600_000);
			if (t.length >= 10) return json({ ok: false, reason: 'slow down' }, 429);
			t.push(now);
			if (this.tries.size > 5000) this.tries.clear();
			this.tries.set(ip, t);
			const name = typeof b?.name === 'string' && /^\w{2,16}$/.test(b.name) ? b.name : '', code = typeof b?.code === 'string' ? b.code.toUpperCase() : '', c = this.codes.get(code);
			if (!name || !c || c.until < now) return json({ ok: false }, 400);
			const p = this.record(name);
			if (!p) return json({ ok: false }, 400);
			if (p.discordId && p.discordId !== c.id) return json({ ok: false, reason: 'linked' }, 400); // a name is claimed by whoever links first; the bot can unlink
			const before = ownerOf(c.id);
			if (before && before !== p) { delete before.discordId; delete before.discord; }
			p.name = name;
			p.discordId = c.id;
			p.discord = c.tag;
			this.codes.delete(code);
			this.storage.put('progress', this.progress);
			return json({ ok: true, discord: c.tag });
		}
		if (!this.env.CREATOR_SECRET || request.headers.get('x-internal') !== this.env.CREATOR_SECRET) return json({ ok: false }, 401);
		const id = typeof b?.id === 'string' && /^\d{5,25}$/.test(b.id) ? b.id : '';
		if (op === 'start') {
			if (!id) return json({ ok: false }, 400);
			for (const [k, v] of this.codes) if (v.id === id || v.until < now) this.codes.delete(k);
			if (this.codes.size > 2000) return json({ ok: false }, 503);
			const letters = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789', r = crypto.getRandomValues(new Uint8Array(6));
			const code = Array.from(r, x => letters[x % 32]).join('');
			this.codes.set(code, { id, tag: String(b.tag ?? '').replace(/[^\w.\-@ #]/g, '').slice(0, 32) || 'discord', until: now + 600_000 });
			return json({ ok: true, code, expires: 600 });
		}
		const p = id ? ownerOf(id) : this.progress.get(String(b?.name ?? '').toLowerCase());
		if (op === 'lookup') return p?.discordId ? json({ ok: true, name: p.name ?? '', id: p.discordId, discord: p.discord }) : json({ ok: false }, 404);
		if (op === 'remove') {
			if (p) { delete p.discordId; delete p.discord; this.storage.put('progress', this.progress); }
			return json({ ok: !!p });
		}
		return json({ ok: false }, 404);
	}

	record(name) {
		const low = name.toLowerCase();
		let p = this.progress.get(low);
		if (!p && this.progress.size < 20000) this.progress.set(low, p = { ...blank(), name });
		return p;
	}

	/** The people the owner can pick on the developer page: online ones, ranked ones, beta testers, linked ones, and whoever matches the search. At most 60. */
	people(query) {
		const q = query.toLowerCase(), now = Date.now(), seen = new Map(), rank = new Map();
		for (const r of this.ranks.values()) rank.set(r.name.toLowerCase(), r);
		const online = new Map([...this.users.values()].map(u => [u.name.toLowerCase(), u]));
		const add = (low, name) => { if (!seen.has(low) && /^\w{2,16}$/.test(name)) seen.set(low, name); };
		for (const [low, u] of online) if (!q || low.includes(q)) add(low, u.name);
		for (const [low, r] of rank) if (!q || low.includes(q)) add(low, r.name);
		for (const [low, p] of this.progress) if (q ? low.includes(q) : p.beta || p.premium || p.discordId) add(low, p.name ?? low);
		return [...seen].map(([low, name]) => {
			const p = this.progress.get(low) ?? blank(), v = view(name, p, now), u = online.get(low);
			return [name, u ? 1 : 0, u?.rank ?? rank.get(low)?.rank ?? 0, v.level, v.xp, v.tier, p.premium ? 1 : 0, p.beta ? 1 : 0, p.discord ?? ''].join(',');
		}).sort((a, b) => b.split(',')[1] - a.split(',')[1] || a.localeCompare(b)).slice(0, 60);
	}

	/** One admin edit from the owner's game. */
	admin(name, field, value) {
		if (!/^\w{2,16}$/.test(name)) return false;
		const p = this.record(name);
		if (!p || !adminSet(p, field, value, Date.now())) return false;
		this.storage.put('progress', this.progress);
		return true;
	}

	quest(name, id, amount) {
		const p = this.record(name);
		if (p && questAward(p, id, amount, Date.now())) this.storage.put('progress', this.progress);
	}

	give(name, source, amount) {
		const p = this.record(name);
		const got = p ? award(p, source, amount, Date.now()) : 0;
		if (got) this.storage.put('progress', this.progress);
		return got;
	}

	/** Creator rank (5): given or taken back by name, never touches another rank. */
	grant(name, on, tiktok = '') {
		const low = name.toLowerCase(), u = [...this.users.values()].find(u => u.name.toLowerCase() === low);
		if (u?.rank === OWNER) return false;
		let had = 0;
		for (const [id, r] of this.ranks) if (r.name.toLowerCase() === low || id === u?.id) had = r.rank;
		if (had && had !== 5) return false;
		for (const [id, r] of this.ranks) if (r.name.toLowerCase() === low || id === u?.id) this.ranks.delete(id);
		if (on && this.ranks.size < MAX_RANKS) this.ranks.set(u ? u.id : '?' + low, { rank: 5, name: u ? u.name : name, tiktok });
		this.storage.put('ranks', this.ranks);
		if (u) {
			u.rank = on ? 5 : 0;
			u.send('RANK', u.rank);
			u.look(u.wish);
		}
		return true;
	}

	async fetch(request) {
		if (request.method === 'GET' && new URL(request.url).pathname === '/internal/creators') {
			const list = {};
			for (const r of this.ranks.values()) if (r.rank === 5 && r.tiktok && !r.name.startsWith('?')) list[r.name] = r.tiktok;
			return new Response(JSON.stringify(list), { headers: { 'content-type': 'application/json', 'cache-control': 'public, max-age=300' } });
		}
		const url = new URL(request.url);
		if (request.method === 'GET' && url.pathname === '/internal/players') {
			const now = Date.now(), out = [];
			for (const n of (url.searchParams.get('names') ?? '').split(',').slice(0, 40)) if (/^\w{2,16}$/.test(n)) out.push(view(n, this.progress.get(n.toLowerCase()) ?? blank(), now));
			return new Response(JSON.stringify(out), { headers: { 'content-type': 'application/json', 'cache-control': 'public, max-age=60' } });
		}
		if (url.pathname === '/internal/beta-build') {
			if (request.method === 'GET') {
				const b = await this.storage.get('beta-build');
				return b ? new Response(JSON.stringify(b), { headers: { 'content-type': 'application/json', 'cache-control': 'public, max-age=60' } }) : new Response(null, { status: 404 });
			}
			if (!this.env.CREATOR_SECRET || request.headers.get('x-internal') !== this.env.CREATOR_SECRET) return new Response(null, { status: 401 });
			let b;
			try { b = JSON.parse(await request.text()); } catch { return new Response('bad json', { status: 400 }); }
			if (b?.action === 'remove') { await this.storage.put('beta-build', null); return new Response('ok'); }
			if (typeof b?.version !== 'string' || !/^\d+\.\d+\.\d+[\w.+-]{0,30}$/.test(b.version)) return new Response('bad version', { status: 400 });
			if (typeof b.link !== 'string' || b.link.length > 300 || b.link.includes('..') || !BUILD.test(b.link)) return new Response('bad link', { status: 400 });
			await this.storage.put('beta-build', { version: b.version, link: b.link });
			return new Response('ok');
		}
		if (url.pathname.startsWith('/internal/link/')) return this.link(url.pathname.slice(15), request);
		if (url.pathname === '/internal/xp' || url.pathname === '/internal/premium' || url.pathname === '/internal/beta') {
			if (!this.env.CREATOR_SECRET || request.headers.get('x-internal') !== this.env.CREATOR_SECRET) return new Response(null, { status: 401 });
			let body;
			try { body = JSON.parse(await request.text()); } catch { return new Response('bad json', { status: 400 }); }
			if (typeof body?.name !== 'string' || !/^\w{2,16}$/.test(body.name)) return new Response('bad name', { status: 400 });
			if (url.pathname === '/internal/beta') { // the beta tester programme, kept on the player's record: no rank is touched
				const remove = body.action === 'remove', p = remove ? this.progress.get(body.name.toLowerCase()) : this.record(body.name);
				if (!remove && !p) return new Response('full', { status: 507 });
				if (!remove && body.discordId !== undefined && !/^\d{5,25}$/.test(String(body.discordId))) return new Response('bad id', { status: 400 });
				if (p) {
					if (!remove && !p.beta) p.betaAt = Date.now(); // the day of the acceptance decides closed or public beta
					p.beta = !remove;
					if (remove) {
						delete p.betaId;
						delete p.betaAt;
					}
					else if (body.discordId !== undefined) p.betaId = String(body.discordId);
					this.storage.put('progress', this.progress);
				}
				return new Response('ok');
			}
			if (url.pathname === '/internal/premium') {
				const p = this.record(body.name);
				if (!p) return new Response('full', { status: 507 });
				p.premium = body.premium === true;
				this.storage.put('progress', this.progress);
				return new Response('ok');
			}
			return new Response(String(this.give(body.name, String(body.source), Number(body.amount))));
		}
		if (new URL(request.url).pathname === '/internal/creator') {
			if (!this.env.CREATOR_SECRET || request.headers.get('x-internal') !== this.env.CREATOR_SECRET) return new Response(null, { status: 401 });
			let body;
			try { body = JSON.parse(await request.text()); } catch { return new Response('bad json', { status: 400 }); }
			if (typeof body?.name !== 'string' || !/^\w{2,16}$/.test(body.name)) return new Response('bad name', { status: 400 });
			const tiktok = typeof body.tiktok === 'string' ? body.tiktok.replace(/^@/, '') : '';
			if (tiktok && !/^[\w.]{2,24}$/.test(tiktok)) return new Response('bad tiktok name', { status: 400 });
			return new Response(this.grant(body.name, body.action !== 'remove', tiktok) ? 'ok' : 'not allowed', { status: 200 });
		}
		const from = request.headers.get('CF-Connecting-IP') ?? '';
		if ((this.waiting.get(from) ?? 0) >= 20 || this.users.size >= MAX_USERS) return new Response(null, { status: 503 });
		const [client, server] = Object.values(new WebSocketPair());
		server.accept();
		server.binaryType = 'arraybuffer';
		new User(this, server, from, new URL(request.url).host);
		return new Response(null, { status: 101, webSocket: client });
	}

	count(from, by) {
		const n = (this.waiting.get(from) ?? 0) + by;
		if (n > 0) this.waiting.set(from, n);
		else this.waiting.delete(from);
	}
}

class User {
	constructor(hub, ws, from, host) {
		Object.assign(this, { hub, ws, from, host, id: null, name: '', outfit: '', server: '', key: '', rank: 0, wish: '', emoteSince: Date.now(), friends: new Set(), seen: new Set(), party: null, hidden: false, stage: 'hello', window: 0, count: 0, asks: 0, flow: false, other: null, early: [] });
		hub.count(from, 1);
		this.counted = true;
		this.timer = setTimeout(() => this.end(4003, 'login took too long'), 30000);
		ws.addEventListener('message', e => {
			this.message(e.data).catch(() => this.end(4004, 'message'));
		});
		ws.addEventListener('close', () => this.end());
		ws.addEventListener('error', () => this.end());
	}

	known() {
		clearTimeout(this.timer);
		if (this.counted) this.hub.count(this.from, -1);
		this.counted = false;
	}

	send(...fields) {
		try {
			this.ws.send(fields.join('\t'));
		} catch {
			this.end();
		}
	}

	async message(data) {
		if (this.stage === 'pipe') return this.bytes(data);
		const now = Date.now();
		if (now - this.window > 1000) {
			this.window = now;
			this.count = this.asks = this.carCount = 0;
		}
		if (typeof data !== 'string' || data.length > MAX_MESSAGE) return this.end(4004, 'message');
		// questions only cost an answer: too many stay unanswered. Older clients ask in every frame and must not be thrown out for it.
		if (/^(FIND|RANKS|PEOPLE)\b/.test(data)) {
			if (++this.asks > FLOOD) return this.end(4008, 'too fast');
			if (this.asks > ASKS) return;
		} else if (data.startsWith('CAR\t')) { // ten a second while driving: too many are dropped, nobody is thrown out for them
			if (++this.carCount > FLOOD) return this.end(4008, 'too fast');
			if (this.carCount > CAR_RATE) return;
		} else if (++this.count > PER_SECOND) return this.end(4008, 'too fast');
		if (this.stage === 'hello') return data.startsWith('PIPE\t') ? this.pipe(data.slice(5)) : this.hello(data.split('\t'));
		if (this.stage === 'ready') {
			if (data.startsWith('BUILD\t')) return void (this.build = data.slice(6, 70));
			this.stage = 'checking';
			let name;
			try {
				name = await prove(data.split('\t'), this.host, this.nonce, this.claimed);
			} catch (e) {
				return this.end(4001, String(e.message).slice(0, 60)); // only says which check failed
			}
			return this.welcome(name);
		}
		if (this.stage !== 'in') return this.end();
		await this.handle(data.split('\t'));
	}

	hello(a) {
		if (a.length !== 4 || a[0] !== 'HELLO' || a[1] !== '1' || !/^\w{2,16}$/.test(a[2]) || !UUID.test(a[3])) return this.end();
		this.name = a[2];
		this.claimed = a[3].toLowerCase();
		if (!this.hub.check) return this.welcome(a[2]);
		this.stage = 'ready';
		this.nonce = secret(20);
		this.send('CHECK', this.nonce, 'key', 'build');
	}

	welcome(name) {
		if (this.stage === 'over') return;
		this.known();
		this.name = name;
		this.id = this.claimed;
		this.rank = this.hub.rank(this.id, name);
		const { builds, storage } = this.hub;
		if (this.rank === OWNER) {
			if (/^[0-9a-f]{64}$/.test(this.build ?? '') && !builds.includes(this.build)) storage.put('builds', this.hub.builds = [...builds, this.build].slice(-200));
		} else if (this.hub.check && !official([...RELEASES, ...builds], this.build)) return this.end(4009, 'unofficial build');
		this.stage = 'in';
		const old = this.hub.users.get(this.id);
		if (old) old.end(4002, 'signed in again');
		this.hub.users.set(this.id, this);
		this.play = setInterval(() => this.hub.give(this.name, 'play', 10), 300_000); // a little XP for every five minutes online
		this.send('WELCOME', name);
		this.send('RANK', this.rank);
		this.send('COUNT', this.hub.users.size, this.hub.total);
		this.hub.met(this.id).catch(() => {}); // only a number, never a reason to fail
		this.stored(() => {}).catch(() => {});
	}

	/** The saved friends of this account. change edits them, then they are written and, with no change asked for, sent. One after the other. */
	stored(change, tell = true) {
		return this.saving = (this.saving ?? Promise.resolve()).catch(() => {}).then(async () => {
			const k = 'f:' + await this.hub.mark(this.id), kept = await this.hub.storage.get(k) ?? { friends: {}, sent: [] };
			const before = JSON.stringify(kept);
			change(kept);
			if (JSON.stringify(kept) !== before) await this.hub.storage.put(k, kept);
			if (tell) this.send('LIST', Object.entries(kept.friends).map(e => e.join(',')).join(';'), kept.sent.join(';'));
		});
	}

	handle(a) {
		const x = a[1] ?? '', { users } = this.hub;
		switch (a[0]) {
			case 'LOOK': return this.look(x);
			case 'STATE':
				this.server = x.length < 120 && /^([\w.:\-]*|@)$/.test(x) ? x : '';
				return this.tellAll();
			case 'KEY': // public half, friends compare it themselves
				if (/^[A-Za-z0-9+/=]{40,80}$/.test(x)) this.key = x;
				return this.tellAll();
			// only these change the stored list: an old client or an empty install never wipes it
			case 'KEEP': return this.stored(kept => {
				for (const [id, name] of x.split(';').map(e => e.split(','))) if (UUID.test(id) && /^\w{2,16}$/.test(name ?? '') && (id.toLowerCase() in kept.friends || Object.keys(kept.friends).length < MAX_FRIENDS)) kept.friends[id.toLowerCase()] = name;
			}, false);
			case 'DROP': return this.stored(kept => { delete kept.friends[x.toLowerCase()]; }, false);
			case 'WANT': return /^\w{2,16}$/.test(x) ? this.stored(kept => { kept.sent = [...new Set([...kept.sent, x.toLowerCase()])].slice(-20); }, false) : undefined;
			case 'UNWANT': return this.stored(kept => { kept.sent = kept.sent.filter(n => n !== x.toLowerCase()); }, false);
			case 'FRIENDS': return this.setFriends(new Set(ids(x, MAX_SEEN)));
			case 'CLAIM': { // the player took a pass reward; the game checked the tier, this is only remembered
				const p = this.name && this.hub.record(this.name);
				if (p && claim(p, x)) this.hub.storage.put('progress', this.hub.progress);
				return;
			}
			case 'XP': if (x === 'quest' && this.name) { this.hub.quest(this.name, a[2], Number(a[3])); return; } if ((x === 'kill' || x === 'task') && this.name) this.hub.give(this.name, x, Number(a[2])); return; // the only sources a game may report, limited by progress.js
			case 'SEE': return this.see(new Set(ids(x, MAX_SEEN)));
			case 'ASK': {
				const u = [...users.values()].find(u => u !== this && u.name.toLowerCase() === x.toLowerCase());
				return u ? u.send('ASKED', this.id, this.name) : this.send('ERROR', 'offline');
			}
			case 'YES': return this.to(x)?.send('ADDED', this.id, this.name);
			case 'NO': return this.to(x)?.send('REFUSED', this.id, this.name);
			case 'HIDE':
				this.hidden = x === '1';
				return;
			case 'FIND': { // who uses Atomic right now: names only, no status, nobody who switched it off
				if (!/^\w{0,16}$/.test(x)) return;
				const q = x.toLowerCase(), hits = [];
				for (const u of users.values()) {
					if (u !== this && !u.hidden && u.name.toLowerCase().startsWith(q)) hits.push(u.id + ',' + u.name);
					if (hits.length >= 20) break;
				}
				return this.send('FOUND', x, hits.join(';'));
			}
			case 'INVITE':
				if (this.mutual(x) && this.server) this.to(x).send('INVITED', this.id, this.name, this.server);
				return;
			case 'NOTE':
				if (this.mutual(x) && a.length === 4 && NOTES.has(a[2]) && a[3].length <= (a[2] === 'msg' ? 800 : 160)) this.to(x).send('NOTE', this.id, this.name, a[2], a[3]);
				return;
			case 'LINK':
				if (this.mutual(x) && a.length === 3 && /^[a-z0-9:]{1,24}$/.test(a[2])) this.link(this.to(x), a[2]);
				return;
			case 'PIC': // a shared picture, only to the Atomic players on the same server: both have each other in the player list
				if (Date.now() - (this.picAt ?? 0) < 3000 || !new RegExp('^https?://' + this.host.replace(/\./g, '\\.') + '/p/\\w{12}$').test(x)) return;
				this.picAt = Date.now();
				for (const u of this.seen) {
					const other = users.get(u);
					if (other && other.seen.has(this.id)) other.send('PIC', this.id, this.name, x);
				}
				return;
			case 'GATHER': // come into my emote: to the Atomic players on the same server, their game asks only those who stand near
				if (Date.now() - (this.gatherAt ?? 0) < 10_000 || !emote(this.outfit)) return;
				this.gatherAt = Date.now();
				for (const o of this.around()) o.send('GATHER', this.id, this.name, emote(this.outfit));
				return;
			case 'JOIN': return this.join(x);
			case 'CAR': return this.drive(x, a.slice(2));
			case 'SHOT': return this.shot();
			case 'UNSHOT': return this.unshot(x);
			case 'PARTY': return this.group(x, a[2] ?? '');
			case 'RANKS': return this.rank === OWNER ? this.ranks() : undefined;
			case 'PEOPLE': return this.rank === OWNER ? this.send('PEOPLE', this.hub.people(x.slice(0, 16).replace(/\W/g, '')).join(';')) : undefined;
			case 'ADMIN': return this.rank === OWNER && (this.hub.admin(x, a[2] ?? '', a[3] ?? '') ? this.send('ADMIN', x, a[2]) : this.send('ADMIN', x, '!' + (a[2] ?? '')));
			case 'SETRANK': return this.rank === OWNER && /^\w{2,16}$/.test(x) && /^[0-5]$/.test(a[2]) ? this.setRank(x, +a[2]) : undefined;
		}
	}

	/** A ticket to upload one picture. */
	async shot() {
		if (Date.now() - (this.shotAt ?? 0) < 2000) return this.send('TICKET', '', 'fast');
		this.shotAt = Date.now();
		const p = this.hub.env.PICTURES, r = await p.get(p.idFromName('all')).fetch('https://pictures/ticket/' + await this.hub.mark(this.id));
		this.send('TICKET', r.ok ? await r.text() : '', r.ok ? '' : 'many');
	}

	async unshot(id) {
		if (!/^[A-Za-z0-9]{12}$/.test(id)) return;
		const p = this.hub.env.PICTURES;
		await p.get(p.idFromName('all')).fetch('https://pictures/drop/' + id + '?who=' + (this.rank === OWNER ? 'owner' : await this.hub.mark(this.id)));
	}

	to(id) {
		return this.hub.users.get(id.toLowerCase());
	}

	/** Status is visible only if both have each other in the list. */
	mutual(id) {
		const u = this.to(id);
		return !!u && this.friends.has(u.id) && u.friends.has(this.id);
	}

	look(s) {
		if (s.length > 300) return;
		this.wish = s;
		const kind = betaKind(this.hub.progress.get(this.name.toLowerCase()) ?? {});
		s = s.split(';').map((p, i) => i < 5 && ((NEEDS[p] ?? 0) > this.rank || BETA_CAPES[p] !== undefined && !BETA_CAPES[p].includes(kind)) ? 'None' : p).join(';');
		if (emote(s) !== emote(this.outfit)) {
			const lead = this.circle && this.hub.users.get(this.circle.id);
			if (lead && emote(s) && emote(lead.outfit) === emote(s)) this.emoteSince = lead.emoteSince; // the common start
			else {
				this.circle = null;
				this.emoteSince = Date.now();
			}
		}
		this.outfit = s;
		for (const u of this.hub.users.values()) if (u.seen.has(this.id)) this.show(u);
	}

	/** Sends this user's look to u, with the age of the emote so everybody dances in step. */
	show(u) {
		u.send('USER', this.id, this.name, this.outfit, Date.now() - this.emoteSince, this.rank, this.circle && emote(this.outfit) ? this.circle.id + ',' + this.circle.seat : '');
	}

	/** Everybody who has this player in the list and is in the list of this player. */
	around() {
		return [...this.seen].map(id => this.hub.users.get(id)).filter(u => u && u !== this && u.seen.has(this.id));
	}

	/** Into the emote of another player. The relay gives the place in the circle, so all games draw the same one. The look with the emote comes right after. */
	join(id) {
		let lead = UUID.test(id) ? this.to(id) : null;
		if (lead?.circle) lead = this.hub.users.get(lead.circle.id);
		if (!lead || lead === this || !emote(lead.outfit) || !this.around().includes(lead)) return this.send('SEAT', '');
		const taken = new Set([...this.hub.users.values()].filter(u => u !== this && u.circle?.id === lead.id && emote(u.outfit)).map(u => u.circle.seat));
		let seat = 1;
		while (taken.has(seat)) seat++;
		if (seat >= CIRCLE || PAIRS.has(emote(lead.outfit)) && seat > 1) return this.send('SEAT', ''); // a pair is two
		this.circle = { id: lead.id, seat };
		this.send('SEAT', lead.id, seat, Date.now() - lead.emoteSince, emote(lead.outfit));
		if (emote(this.outfit) !== emote(lead.outfit)) return;
		this.emoteSince = lead.emoteSince;
		for (const u of this.hub.users.values()) if (u.seen.has(this.id)) this.show(u);
	}

	/** The cars of this player for those who see each other. No car: they are gone. The last text is kept for whoever comes later. */
	drive(where, cars) {
		const me = this.name.toLowerCase();
		if (!/^[a-z0-9_.:\/-]{1,80}$/.test(where) || cars.length > CARS) return;
		for (const c of cars) {
			const m = CAR.exec(c);
			if (!m || m[4].toLowerCase() !== me || m[3] && m[3].toLowerCase() !== me) return;
		}
		this.cars = cars.length ? [where, ...cars] : null;
		for (const u of this.around().slice(0, CAR_VIEWERS)) u.send('CAR', this.id, where, ...cars);
	}

	/** Only for the owner: everybody with a rank. */
	ranks() {
		this.send('RANKS', [...this.hub.ranks].map(([id, r]) => r.name + ',' + r.rank + ',' + (this.hub.users.has(id) ? 1 : 0)).join(';'));
	}

	setRank(name, rank) {
		const { ranks, users, storage } = this.hub, low = name.toLowerCase(), u = [...users.values()].find(u => u.name.toLowerCase() === low);
		if (u?.rank === OWNER) return;
		for (const [id, r] of ranks) if (r.name.toLowerCase() === low || id === u?.id) ranks.delete(id);
		if (rank > 0 && ranks.size < MAX_RANKS) ranks.set(u ? u.id : '?' + low, { rank, name: u ? u.name : name });
		storage.put('ranks', ranks);
		if (u) {
			u.rank = rank;
			u.send('RANK', rank);
			u.look(u.wish);
		}
		this.ranks();
	}

	see(now) {
		const before = this.seen;
		this.seen = now;
		for (const t of now) {
			const u = this.hub.users.get(t);
			if (!u || u === this || before.has(t)) continue;
			u.show(this);
			if (!u.seen.has(this.id)) continue; // now both see each other
			if (u.cars) this.send('CAR', u.id, ...u.cars);
			if (this.cars) u.send('CAR', this.id, ...this.cars);
		}
	}

	tell(u) {
		u?.send('FRIEND', this.id, this.name, 1, this.server, this.key);
	}

	tellAll() {
		for (const f of this.friends) if (this.mutual(f)) this.tell(this.to(f));
	}

	setFriends(now) {
		const before = this.friends;
		this.friends = now;
		for (const f of now) if (this.mutual(f)) {
			this.to(f).tell(this);
			if (!before.has(f)) this.tell(this.to(f));
		}
		for (const f of before) {
			const u = this.to(f);
			if (!now.has(f) && u?.friends.has(this.id)) u.send('FRIEND', this.id, this.name, 0, '');
		}
	}

	group(what, target) {
		if (what === 'leave') return this.leave();
		const u = UUID.test(target) ? this.to(target) : null;
		if (!u) return;
		if (what === 'invite' && this.mutual(target)) {
			if (!this.party) {
				this.party = { members: new Set([this]), asked: new Set() };
				this.update(this.party);
			}
			if (this.party.members.size >= 12) return;
			this.party.asked.add(u.id);
			u.send('PARTYASK', this.id, this.name);
		} else if (what === 'join' && u.party?.asked.delete(this.id)) {
			this.leave();
			this.party = u.party;
			this.party.members.add(this);
			this.update(this.party);
		}
	}

	leave() {
		const p = this.party;
		if (!p) return;
		this.party = null;
		p.members.delete(this);
		if (this.stage !== 'over') this.send('PARTY', '');
		this.update(p);
	}

	update(p) {
		const all = [...p.members].map(m => m.id + ',' + m.name).join(';');
		for (const m of [...p.members]) m.send('PARTY', all);
	}

	// ---- direct lines ----

	/** The one who said yes sends LINK. Both get the same secret key and open a pipe with it. */
	link(u, what) {
		const now = Date.now(), { lines } = this.hub;
		for (const [k, l] of lines) if (now - l.since > 60000) lines.delete(k);
		if (lines.size >= 2 * MAX_PIPES) return;
		const key = secret(24);
		lines.set(key, { since: now, first: null });
		this.send('LINK', key, u.id, what, 1);
		u.send('LINK', key, this.id, what, 0);
	}

	pipe(data) {
		const [key, version] = data.split('\t'), line = this.hub.lines.get(key);
		if (!line || this.hub.pipes >= MAX_PIPES) return this.end();
		this.known();
		this.stage = 'pipe';
		this.flow = version === '2';
		if (!line.first) {
			line.first = this;
			this.timer = setTimeout(() => this.other || this.end(), 20000);
			return;
		}
		this.hub.lines.delete(key);
		if (line.first.stage !== 'pipe') return this.end();
		this.hub.pipes++;
		this.paired = line.first.paired = true;
		this.other = line.first;
		this.other.other = this;
		if (this.flow && this.other.flow) { // both count what they have read, so nobody sends more than the other can take
			this.send('FLOW');
			this.other.send('FLOW');
		}
		for (const d of this.other.early) this.ws.send(d);
		this.other.early = [];
	}

	// A Worker cannot see how fast the other side reads: unread bytes would pile up in its memory until all connections break. So the clients
	// tell each other how many bytes they have read (short text messages) and wait. Clients before that only limit their speed.
	bytes(data) {
		const size = data.byteLength ?? data.length;
		if (typeof data === 'string' ? !this.flow || !/^\d{1,15}$/.test(data) : size > MAX_CHUNK) return this.end();
		if (this.other) this.other.ws.send(data);
		else if (typeof data !== 'string' && this.early.length < 64) this.early.push(data);
		else this.end();
	}

	end(code = 1000, reason = '') {
		if (this.stage === 'over') return;
		clearInterval(this.play);
		const was = this.stage;
		this.stage = 'over';
		this.known();
		try {
			this.ws.close(code, reason);
		} catch {
			// already closed
		}
		if (was === 'pipe') {
			const o = this.other;
			this.other = null;
			if (this.paired && o && o.stage !== 'over') {
				this.hub.pipes--;
				o.end();
			}
			return;
		}
		if (!this.id || this.hub.users.get(this.id) !== this) return;
		this.hub.users.delete(this.id);
		this.hub.tellCount();
		this.leave();
		for (const u of [...this.hub.users.values()]) {
			if (u.seen.has(this.id)) u.send('GONE', this.id);
			if (this.friends.has(u.id) && u.friends.has(this.id)) u.send('FRIEND', this.id, this.name, 0, '');
		}
	}
}
