// node --test capes.test.mjs - who may wear which cape: decided by the relay, the game only shows it.
import { test } from 'node:test';
import assert from 'node:assert';
import { spawn } from 'node:child_process';
import { PUBLIC_BETA_FROM, betaKind, adminSet } from './progress.js';

const ID = n => String(n).repeat(8) + '-1111-1111-1111-111111111111';
const wear = cape => `None;None;None;None;${cape};1.0;1.0;0;;0;;;;;None;`;

function login(url, name, n) {
	const ws = new WebSocket(url), got = [];
	ws.onmessage = e => got.push(e.data.split('\t'));
	const wait = ms => new Promise(r => setTimeout(r, ms));
	const next = async kind => {
		for (let i = 0; i < 200; i++) {
			const k = got.findIndex(a => a[0] === kind);
			if (k >= 0) return got.splice(k, 1)[0];
			await wait(10);
		}
		throw new Error(name + ' got no ' + kind);
	};
	return new Promise(done => ws.onopen = async () => {
		ws.send(['HELLO', '1', name, ID(n)].join('\t'));
		await next('WELCOME');
		done({ send: (...a) => ws.send(a.join('\t')), next, close: () => ws.close() });
	});
}

async function relay(run) {
	const server = spawn(process.execPath, ['local.mjs'], { cwd: import.meta.dirname });
	try {
		const port = await new Promise(r => server.stdout.on('data', d => r(String(d).match(/port (\d+)/)[1])));
		await run('ws://127.0.0.1:' + port, (path, body) => fetch(`http://127.0.0.1:${port}${path}`, { method: 'POST', body: JSON.stringify(body), headers: { authorization: 'Bearer local-test-secret' } }));
	} finally {
		server.kill();
	}
}

/** What the watcher is told the cape of this player is. */
async function seen(url, watcher, name, n, cape) {
	const w = await login(url, 'Watcher' + n, 7);
	w.send('SEE', ID(n));
	const p = await login(url, name, n);
	p.send('LOOK', wear(cape));
	let out;
	for (let i = 0; i < 5 && out !== cape && out !== 'None'; i++) out = (await w.next('USER'))[3]?.split(';')[4];
	p.close();
	w.close();
	return out;
}

test('beta kind: no date is closed, from 31 December 2026 public', () => {
	assert.equal(betaKind({}), '');
	assert.equal(betaKind({ beta: true }), 'closed');
	assert.equal(betaKind({ beta: true, betaAt: PUBLIC_BETA_FROM - 1 }), 'closed');
	assert.equal(betaKind({ beta: true, betaAt: PUBLIC_BETA_FROM }), 'public');
	const p = { beta: false };
	adminSet(p, 'beta', 1, PUBLIC_BETA_FROM + 5);
	assert.equal(betaKind(p), 'public', 'accepted by the owner after the date');
	adminSet(p, 'beta', 1, PUBLIC_BETA_FROM + 9);
	assert.equal(p.betaAt, PUBLIC_BETA_FROM + 5, 'accepting twice keeps the first day');
	adminSet(p, 'beta', 0, 0);
	assert.equal(p.betaAt, undefined);
});

test('owner cape only for the owner, rank capes by rank, beta capes by kind', () => relay(async (url, call) => {
	assert.equal(await seen(url, 0, 'FelixFGF', 9, 'Owner'), 'Owner', 'the owner wears it');
	assert.equal(await seen(url, 0, 'Alex', 1, 'Owner'), 'None', 'nobody else');
	assert.equal(await seen(url, 0, 'Bo', 2, 'Developer'), 'None', 'the old name of it as well');
	assert.equal(await seen(url, 0, 'Cleo', 3, 'Media'), 'None', 'Media needs the Creator rank');
	assert.equal(await seen(url, 0, 'Dan', 4, 'Closed Beta'), 'None', 'no tester');
	await call('/api/beta', { name: 'Dan', discordId: '123456789012345678' });
	const mine = Date.now() >= PUBLIC_BETA_FROM ? ['Public Beta', 'Closed Beta'] : ['Closed Beta', 'Public Beta']; // accepted today
	assert.equal(await seen(url, 0, 'Dan', 4, mine[0]), mine[0], 'the kind of the day of the acceptance');
	assert.equal(await seen(url, 0, 'Dan', 4, mine[1]), 'None', 'not the other one');
	assert.equal(await seen(url, 0, 'Dan', 4, 'Beta Tester'), 'Beta Tester', 'the old cape still works for every tester');
}));
