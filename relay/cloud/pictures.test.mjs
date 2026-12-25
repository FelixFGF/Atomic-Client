// node --test pictures.test.mjs - shared pictures and videos, without Cloudflare
import test from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { Pictures, web } from './pictures.js';

function service() {
	const db = new DatabaseSync(':memory:'), sql = { exec(q, ...p) { const l = db.prepare(q).all(...p.map(v => v instanceof ArrayBuffer ? new Uint8Array(v) : v)); return { toArray: () => l, one: () => l[0], [Symbol.iterator]: () => l[Symbol.iterator]() }; } };
	const object = new Pictures({ storage: { sql, transactionSync: f => f(), getAlarm: async () => null, setAlarm: async () => {} } });
	const env = { PICTURES: { idFromName: n => n, get: () => ({ fetch: (u, i) => object.fetch(new Request(u, i)) }) } };
	const call = (path, init) => web(new Request('https://x.test' + path, init), env, { waitUntil() {} });
	const up = async body => {
		const ticket = await (await object.fetch(new Request('https://pictures/ticket/me'))).text();
		return call('/up/' + ticket, { method: 'POST', body, headers: { 'Content-Length': String(body.length) } });
	};
	return { call, up };
}

const mp4 = n => { const b = new Uint8Array(n); b.set([0, 0, 0, 24, 0x66, 0x74, 0x79, 0x70], 0); b[n - 1] = 7; return b; };

test('a video can be shared, played in parts, five a day', async () => {
	const { call, up } = service();
	const link = await (await up(mp4(3 << 20))).text(), id = link.split('/p/')[1];
	assert.match(await (await call('/p/' + id)).text(), /<video [^>]*src="\/i\//);
	const whole = await call('/i/' + id);
	assert.equal(whole.headers.get('Content-Type'), 'video/mp4');
	assert.equal((await whole.arrayBuffer()).byteLength, 3 << 20);
	const part = await call('/i/' + id, { headers: { Range: 'bytes=' + ((3 << 20) - 2) + '-' } });
	assert.equal(part.status, 206);
	assert.deepEqual([...new Uint8Array(await part.arrayBuffer())], [0, 7]);
	for (let i = 1; i < 5; i++) assert.equal((await up(mp4(100))).status, 200);
	assert.equal((await up(mp4(100))).status, 429);
});

test('size limits: pictures 4 MB, videos 20 MB', async () => {
	const { up } = service();
	const jpg = new Uint8Array((4 << 20) + 1); jpg.set([0xff, 0xd8, 0xff]);
	assert.equal((await up(jpg)).status, 415);
	assert.equal((await up(mp4((20 << 20) + 1))).status, 400);
});
