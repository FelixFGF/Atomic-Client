// node --test together.test.mjs - emotes in a circle and cars of others: only for players who see each other, checked and limited.
import { test } from 'node:test';
import assert from 'node:assert';
import { spawn } from 'node:child_process';

const ID = n => String(n).repeat(8) + '-1111-1111-1111-111111111111';
const look = e => 'None;None;None;None;None;1.0;1.0;0;' + e + ';0;;;;;None;';
const car = (owner, driver = owner, n = 1, more = {}) => ['c2', n, 'gt3', '12.50', '-61.00', '3.25', '-179.9', '0.0', '1.5', '20.1', '0.0', '-3.2', '0.123', '0.40', '7200', 3, '1.00', '0.00', 0, more.flags ?? 3, driver, owner, 'minecraftoverwor'].join(';');

function login(url, name, n) {
	const ws = new WebSocket(url), got = [];
	let over = 0;
	ws.onmessage = e => got.push(e.data.split('\t'));
	ws.onclose = e => over = e.code || 1;
	const wait = ms => new Promise(r => setTimeout(r, ms));
	const next = async kind => {
		for (let i = 0; i < 200; i++) {
			const k = got.findIndex(a => a[0] === kind);
			if (k >= 0) return got.splice(k, 1)[0];
			await wait(10);
		}
		throw new Error(name + ' got no ' + kind);
	};
	const all = async kind => (await wait(150), got.filter(a => a[0] === kind).map(a => (got.splice(got.indexOf(a), 1), a)));
	return new Promise(done => ws.onopen = async () => {
		ws.send(['HELLO', '1', name, ID(n)].join('\t'));
		await next('WELCOME');
		done({ send: (...a) => ws.send(a.join('\t')), next, all, over: () => over, close: () => ws.close() });
	});
}

async function relay(run) {
	const server = spawn(process.execPath, ['local.mjs'], { cwd: import.meta.dirname });
	try {
		await run('ws://127.0.0.1:' + await new Promise(r => server.stdout.on('data', d => r(String(d).match(/port (\d+)/)[1]))));
	} finally {
		server.kill();
	}
}

test('one emote together: invitation, own seats, the same start', () => relay(async url => {
	const [a, b, c, d] = await Promise.all([login(url, 'Alex', 1), login(url, 'Bo', 2), login(url, 'Cleo', 3), login(url, 'Dan', 4)]);
	a.send('SEE', [ID(2), ID(3), ID(4)].join(','));
	b.send('SEE', [ID(1), ID(3)].join(','));
	c.send('SEE', [ID(1), ID(2)].join(',')); // Dan does not see Alex
	a.send('GATHER'); // without an emote nobody is asked
	a.send('LOOK', look('campfire'));
	await a.all('USER');
	assert.equal((await b.all('GATHER')).length, 0);
	a.send('GATHER');
	assert.deepEqual(await b.next('GATHER'), ['GATHER', ID(1), 'Alex', 'campfire']);
	await c.next('GATHER');
	assert.equal((await d.all('GATHER')).length, 0);
	await new Promise(r => setTimeout(r, 400));
	await b.all('USER');
	await c.all('USER');
	b.send('JOIN', ID(1));
	b.send('LOOK', look('campfire'));
	const seat = await b.next('SEAT');
	assert.deepEqual([seat[1], seat[2], seat[4]], [ID(1), '1', 'campfire']);
	assert.ok(+seat[3] >= 400);
	const shown = (await a.all('USER')).at(-1);
	assert.equal(shown[6], ID(1) + ',1');
	assert.ok(+shown[4] >= 400, 'started with Alex, not now: ' + shown[4]);
	c.send('JOIN', ID(2)); // through Bo into the circle of Alex
	c.send('LOOK', look('campfire'));
	assert.deepEqual((await c.next('SEAT')).slice(1, 3), [ID(1), '2']);
	d.send('JOIN', ID(1));
	assert.deepEqual(await d.next('SEAT'), ['SEAT', '']);
	await a.all('USER');
	b.send('LOOK', look('wave')); // something of its own: out of the circle
	assert.equal((await a.next('USER'))[6], '');
	for (const x of [a, b, c, d]) x.close();
}));

test('cars: only to those who see each other, own name only, the last state for late ones', () => relay(async url => {
	const [a, b, c] = await Promise.all([login(url, 'Alex', 1), login(url, 'Bo', 2), login(url, 'Cleo', 3)]);
	a.send('SEE', [ID(2), ID(3)].join(','));
	b.send('SEE', ID(1));
	await b.all('USER');
	a.send('CAR', 'minecraft:overworld', car('Alex'), car('Alex', '', 2));
	assert.deepEqual(await b.next('CAR'), ['CAR', ID(1), 'minecraft:overworld', car('Alex'), car('Alex', '', 2)]);
	assert.equal((await c.all('CAR')).length, 0, 'Cleo does not have Alex in the list');
	for (const bad of [car('Bo'), car('Alex', 'Bo'), car('Alex') + ';x', car('Alex').replace('7200', 'NaN'), 'c2;1', car('Alex').replace('gt3', '../x')]) a.send('CAR', 'minecraft:overworld', bad);
	a.send('CAR', 'over world', car('Alex'));
	assert.equal((await b.all('CAR')).length, 0, 'a broken or foreign text got through');
	c.send('SEE', ID(1));
	assert.equal((await c.next('CAR')).length, 5);
	await new Promise(r => setTimeout(r, 1100));
	for (let i = 0; i < 100; i++) a.send('CAR', 'minecraft:overworld', car('Alex'));
	const n = (await b.all('CAR')).length;
	assert.ok(n >= 10 && n <= 24, n + ' of 100 passed on');
	assert.equal(a.over(), 0, 'not thrown out');
	await new Promise(r => setTimeout(r, 1100));
	a.send('CAR', 'minecraft:overworld');
	assert.equal((await b.next('CAR')).length, 3);
	for (const x of [a, b, c]) x.close();
}));

test('a pair is two: the second guest of a high five gets no seat, a circle takes more', () => relay(async url => {
	const [a, b, c] = await Promise.all([login(url, 'Alex', 1), login(url, 'Bo', 2), login(url, 'Cleo', 3)]);
	for (const [u, others] of [[a, [2, 3]], [b, [1, 3]], [c, [1, 2]]]) u.send('SEE', others.map(ID).join(','));
	a.send('LOOK', look('high_five'));
	await new Promise(r => setTimeout(r, 400));
	await b.all('USER');
	await c.all('USER');
	b.send('JOIN', ID(1));
	assert.equal((await b.next('SEAT'))[2], '1');
	b.send('LOOK', look('high_five')); // the look follows the seat
	await new Promise(r => setTimeout(r, 100));
	c.send('JOIN', ID(1));
	assert.equal((await c.next('SEAT'))[1], '', 'no third one in a pair');
	a.send('LOOK', look('circle_warm'));
	await new Promise(r => setTimeout(r, 200));
	c.send('JOIN', ID(1));
	assert.equal((await c.next('SEAT'))[2], '2', 'a circle has room');
}));
