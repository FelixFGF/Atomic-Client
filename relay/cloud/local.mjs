// Runs worker.js on this computer for the tests, without Cloudflare: node local.mjs [port]. Listens on 127.0.0.1 only and does not check accounts.
import { timingSafeEqual as nodeEqual } from 'node:crypto';
import { createServer } from 'node:http';
import { createHash } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { readFileSync } from 'node:fs';

class Side extends EventTarget {
	accept() {}
	send(d) { if (!this.closed) this.out(d); }
	close() { if (!this.closed) { this.closed = true; this.shut(); } }
	give(data) { const e = new Event('message'); e.data = data; this.dispatchEvent(e); }
	gone() { if (!this.closed) { this.closed = true; this.dispatchEvent(new Event('close')); } }
}
globalThis.WebSocketPair = class { constructor() { this[0] = {}; this[1] = new Side(); this[0].server = this[1]; } };
const Plain = globalThis.Response;
globalThis.Response = class extends Plain { constructor(body, init = {}) { super(body, init.webSocket ? {} : init); if (init.webSocket) { Object.defineProperty(this, 'status', { value: 101 }); this.webSocket = init.webSocket; } } };
const { default: worker, Hub, Pictures } = await import('./worker.js');
const db = new DatabaseSync(':memory:'), sql = { exec(q, ...p) { const l = db.prepare(q).all(...p.map(v => v instanceof ArrayBuffer ? new Uint8Array(v) : v)); return { toArray: () => l, one: () => l[0], [Symbol.iterator]: () => l[Symbol.iterator]() }; } };
let alarm = null;
const pictures = new Pictures({ storage: { sql, transactionSync: f => f(), getAlarm: async () => alarm, setAlarm: async t => { alarm = t; } } });
const kept = new Map(), storage = { get: async k => kept.get(k), put: async (k, v) => { for (const [a, b] of typeof k === 'string' ? [[k, v]] : Object.entries(k)) kept.set(a, b); }, transaction: f => f(storage) };
crypto.subtle.timingSafeEqual ??= nodeEqual; // only the Workers runtime has it
const env = { LOGIN: 'off', CREATOR_SECRET: 'local-test-secret' }, hub = new Hub({ storage, blockConcurrencyWhile: f => f() }, env);
env.HUB = { idFromName: n => n, get: () => hub };
env.PICTURES = { idFromName: n => n, get: () => ({ fetch: (u, i) => pictures.fetch(new Request(u, i)) }) };
const TYPES = { html: 'text/html; charset=utf-8', css: 'text/css', png: 'image/png', jpg: 'image/jpeg' };
env.ASSETS = { fetch: r => { const f = /^\/([a-z]+\.(html|css|png|jpg))?$/.exec(new URL(r.url).pathname); if (!f) return new Plain(null, { status: 404 }); return new Plain(readFileSync(new URL('site/' + (f[1] ?? 'index.html'), import.meta.url)), { headers: { 'Content-Type': TYPES[f[2] ?? 'html'] } }); } };

function frame(op, b) {
	const n = b.length, h = n < 126 ? Buffer.from([0x80 | op, n]) : n < 65536 ? Buffer.from([0x80 | op, 126, n >> 8, n & 255]) : Buffer.from([0x80 | op, 127, 0, 0, 0, 0, n >>> 24, n >> 16 & 255, n >> 8 & 255, n & 255]);
	return Buffer.concat([h, b]);
}
const server = createServer(async (q, r) => {
	const parts = [];
	for await (const c of q) parts.push(c);
	const a = await worker.fetch(new Request('http://' + q.headers.host + q.url, { method: q.method, headers: Object.entries(q.headers).filter(([k]) => !['connection', 'upgrade', 'http2-settings', 'host'].includes(k)), ...parts.length && { body: Buffer.concat(parts) } }), env, { waitUntil() {} });
	r.writeHead(a.status, Object.fromEntries(a.headers)).end(Buffer.from(await a.arrayBuffer()));
});
server.on('upgrade', async (q, s, head) => {
	const res = await worker.fetch(new Request('http://localhost/', { headers: Object.entries(q.headers).filter(([k]) => ['upgrade', 'origin'].includes(k)) }), env);
	if (res.status !== 101) return s.end(`HTTP/1.1 ${res.status} No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n`);
	const side = res.webSocket.server;
	s.write('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ' + createHash('sha1').update(q.headers['sec-websocket-key'] + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest('base64') + '\r\n\r\n');
	side.out = d => s.write(typeof d === 'string' ? frame(1, Buffer.from(d)) : frame(2, Buffer.from(d)));
	side.shut = () => s.end(frame(8, Buffer.alloc(0)));
	let b = head, parts = [], kind = 0;
	const read = () => {
		while (b.length >= 2) {
			let n = b[1] & 127, o = 2;
			if (n === 126) { if (b.length < 4) return; n = b.readUInt16BE(2); o = 4; }
			else if (n === 127) { if (b.length < 10) return; n = Number(b.readBigUInt64BE(2)); o = 10; }
			if (b.length < o + 4 + n) return;
			const mask = b.subarray(o, o + 4), d = Buffer.from(b.subarray(o + 4, o + 4 + n)), op = b[0] & 15, last = b[0] & 128;
			for (let i = 0; i < n; i++) d[i] ^= mask[i & 3];
			b = b.subarray(o + 4 + n);
			if (op === 8) return side.gone();
			if (op === 9) s.write(frame(10, d));
			if (op > 2) continue;
			if (op) kind = op;
			parts.push(d);
			if (last) { const all = Buffer.concat(parts); parts = []; side.give(kind === 1 ? all.toString() : all.buffer.slice(all.byteOffset, all.byteOffset + all.length)); }
		}
	};
	s.on('data', d => { b = Buffer.concat([b, d]); read(); });
	s.on('end', () => s.end()); // node keeps upgraded sockets half open
	s.on('close', () => side.gone());
	s.on('error', () => side.gone());
	read();
});
server.listen(Number(process.argv[2] ?? 0), '127.0.0.1', () => console.log('port ' + server.address().port));
