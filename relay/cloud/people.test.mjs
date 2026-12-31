// node --test people.test.mjs - beta tester programme, premium by Discord link, admin edits from the owner's account.
import { test } from 'node:test';
import assert from 'node:assert';
import { spawn } from 'node:child_process';
import { adminSet, levelXp } from './progress.js';
import { blank, level, premium, view } from './progress.js';

const OWNER = '11111111-1111-1111-1111-111111111111', ALEX = '22222222-2222-2222-2222-222222222222';

function login(url, name, id) {
	const ws = new WebSocket(url), got = [];
	ws.onmessage = e => got.push(e.data.split('\t'));
	const next = async what => {
		for (let i = 0; i < 100; i++) {
			const k = got.findIndex(a => a[0] === what);
			if (k >= 0) return got.splice(k, 1)[0];
			await new Promise(r => setTimeout(r, 10));
		}
		return null;
	};
	return new Promise(done => ws.onopen = () => {
		ws.send(['HELLO', '1', name, id].join('\t'));
		done({ send: (...a) => ws.send(a.join('\t')), next, close: () => ws.close() });
	});
}

async function relay(run) {
	const server = spawn(process.execPath, ['local.mjs'], { cwd: import.meta.dirname });
	try {
		const port = await new Promise(r => server.stdout.on('data', d => r(String(d).match(/port (\d+)/)[1])));
		await run(port, (path, body, auth = true) => fetch(`http://127.0.0.1:${port}${path}`, { method: 'POST', body: JSON.stringify(body), headers: auth ? { authorization: 'Bearer local-test-secret' } : {} }), async n => (await (await fetch(`http://127.0.0.1:${port}/api/player/${n}`)).json())[0]);
	} finally {
		server.kill();
	}
}

test('beta: auth, grant, remove, case-insensitive, no rank touched', () => relay(async (port, call, player) => {
	assert.strictEqual((await call('/api/beta', { name: 'Alex', discordId: '123456789012345678' }, false)).status, 401, 'wrong secret');
	assert.strictEqual((await call('/api/beta', { name: 'x' })).status, 400, 'bad name');
	assert.strictEqual((await call('/api/beta', { name: 'Alex', discordId: 'abc' })).status, 400, 'bad id');
	assert.strictEqual(await (await call('/api/beta', { name: 'Alex', discordId: '123456789012345678' })).text(), 'ok');
	assert.strictEqual((await player('alex')).beta, true, 'name is case-insensitive');
	assert.strictEqual((await player('ALEX')).name, 'ALEX');
	await call('/api/creator', { name: 'Alex' });
	assert.strictEqual(await (await call('/api/beta', { name: 'ALEX', action: 'remove' })).text(), 'ok');
	assert.strictEqual((await player('Alex')).beta, undefined, 'removed');
	assert.strictEqual(await (await call('/api/beta', { name: 'Nobody', action: 'remove' })).text(), 'ok');
	const c = await login('ws://127.0.0.1:' + port, 'Alex', ALEX);
	await c.next('RANK');
	await call('/api/beta', { name: 'Alex', discordId: '123456789012345678' });
	assert.strictEqual((await player('Alex')).beta, true, 'a creator can also be beta');
	c.send('LOOK', 'None;None;None;None;Beta Tester;;;;');
	c.close();
}));

test('premium follows the Discord link, old flag still counts', () => relay(async (port, call, player) => {
	assert.strictEqual((await player('Bob')).premium, false);
	const start = await (await call('/api/link/start', { id: '123456789012345678', tag: 'bob' })).json();
	await call('/api/link/confirm', { name: 'Bob', code: start.code }, false);
	assert.strictEqual((await player('Bob')).premium, true, 'linked');
	await call('/api/link/remove', { id: '123456789012345678' });
	assert.strictEqual((await player('Bob')).premium, false, 'unlinked');
	await call('/api/premium', { name: 'Bob', premium: true });
	assert.strictEqual((await player('Bob')).premium, true, 'old flag');
	assert.ok(premium({ discordId: '1' }) && !premium(blank()));
}));

test('admin edits: only the owner, every value checked', () => relay(async (port, call, player) => {
	const url = 'ws://127.0.0.1:' + port;
	const alex = await login(url, 'Alex', ALEX);
	await alex.next('RANK');
	alex.send('ADMIN', 'Bob', 'level', '50');
	alex.send('PEOPLE', '');
	assert.strictEqual(await alex.next('PEOPLE'), null, 'others get no list');
	assert.strictEqual((await player('Bob')).level, 1, 'others change nothing');
	const o = await login(url, 'FelixFGF', OWNER);
	assert.deepEqual(await o.next('RANK'), ['RANK', '9']);
	o.send('ADMIN', 'Bob', 'level', '50');
	assert.deepEqual(await o.next('ADMIN'), ['ADMIN', 'Bob', 'level']);
	assert.strictEqual((await player('Bob')).level, 50);
	o.send('ADMIN', 'Bob', 'level', '9999');
	o.send('ADMIN', 'Bob', 'tier', '51');
	o.send('ADMIN', 'Bob', 'premium', 'yes');
	o.send('ADMIN', 'Bob', 'unlock', '<script>');
	o.send('ADMIN', 'B', 'level', '5');
	o.send('ADMIN', 'Bob', 'tier', '12');
	o.send('ADMIN', 'Bob', 'beta', '1');
	o.send('ADMIN', 'Bob', 'xp', '-100000000');
	o.send('ADMIN', 'Bob', 'unlock', 'mercedes sls AMG');
	o.send('ADMIN', 'Bob', 'unlock', 'Nebula');
	await o.next('ADMIN'); await o.next('ADMIN'); await o.next('ADMIN');
	const b = await player('Bob');
	assert.strictEqual(b.level, 50, 'bad level refused');
	assert.strictEqual(b.tier, 12);
	assert.strictEqual(b.beta, true);
	assert.deepEqual(b.claimed, ['car.sls']);
	o.send('ADMIN', 'Bob', 'xp', '-100000');
	o.send('ADMIN', 'Bob', 'premium', '1');
	await o.next('ADMIN'); await o.next('ADMIN');
	assert.strictEqual((await player('Bob')).premium, true);
	o.send('PEOPLE', 'bo');
	const list = (await o.next('PEOPLE'))[1].split(';').map(r => r.split(','));
	assert.strictEqual(list.find(r => r[0] === 'Bob')[7], '1', 'beta shows in the list');
	assert.ok(list.every(r => r.length === 9));
	o.send('PEOPLE', '');
	assert.ok((await o.next('PEOPLE'))[1].includes('FelixFGF,1,9'), 'online owner listed with rank 9');
	alex.close(); o.close();
}));

test('adminSet: levels, xp and tier follow the same maths as the game', () => {
	const T0 = Date.UTC(2026, 11, 10), p = blank();
	for (const l of [1, 2, 30, 500]) { assert.ok(adminSet(p, 'level', String(l), T0)); assert.strictEqual(level(p.xp), l); }
	assert.ok(adminSet(p, 'tier', '7', T0));
	assert.strictEqual(view('x', p, T0).tier, 7);
	assert.ok(!adminSet(p, 'level', '0', T0) && !adminSet(p, 'xp', '1e9', T0) && !adminSet(p, 'nope', '1', T0));
	assert.strictEqual(levelXp(1), 0);
});

test('beta build: 404 until set, only the bot sets it, only official links', () => relay(async (port, call) => {
	const get = () => fetch(`http://127.0.0.1:${port}/api/beta-build`);
	const b = { version: '0.2.0-beta.3', link: 'https://atomic-relay.felixfgf-live.workers.dev/beta/atomic-client-0.2.0-beta.3.jar' };
	assert.strictEqual((await get()).status, 404);
	assert.strictEqual((await call('/api/beta-build', b, false)).status, 401);
	for (const link of ['http://modrinth.com/project/atomic-client', 'https://example.com/a.jar', 'https://modrinth.com.example.com/project/atomic-client', 'https://modrinth.com/project/other', 'https://atomic-relay.felixfgf-live.workers.dev@example.com/', 'https://modrinth.com/project/atomic-client/../other'])
		assert.strictEqual((await call('/api/beta-build', { ...b, link })).status, 400, link);
	assert.strictEqual((await call('/api/beta-build', { ...b, version: 'new' })).status, 400);
	assert.strictEqual(await (await call('/api/beta-build', b)).text(), 'ok');
	assert.deepStrictEqual(await (await get()).json(), b);
	await call('/api/beta-build', { action: 'remove' });
	assert.strictEqual((await get()).status, 404);
}));
