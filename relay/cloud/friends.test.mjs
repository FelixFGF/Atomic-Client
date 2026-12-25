// node --test friends.test.mjs - the saved friend list: kept, shared between installs, never wiped by an empty client.
import { test } from 'node:test';
import assert from 'node:assert';
import { spawn } from 'node:child_process';

const A = '11111111-1111-1111-1111-111111111111', B = '22222222-2222-2222-2222-222222222222';

function login(url) {
	const ws = new WebSocket(url), got = [];
	ws.onmessage = e => got.push(e.data.split('\t'));
	const next = async name => {
		for (let i = 0; i < 200; i++) {
			const k = got.findIndex(a => a[0] === name);
			if (k >= 0) return got.splice(k, 1)[0];
			await new Promise(r => setTimeout(r, 10));
		}
		throw new Error('no ' + name);
	};
	return new Promise(done => ws.onopen = () => {
		ws.send(['HELLO', '1', 'Alex', A].join('\t'));
		done({ send: (...a) => ws.send(a.join('\t')), next, close: () => (ws.close(), new Promise(r => setTimeout(r, 50))) });
	});
}

test('friend list lives on the relay', async () => {
	const server = spawn(process.execPath, ['local.mjs'], { cwd: import.meta.dirname });
	try {
		const port = await new Promise(r => server.stdout.on('data', d => r(String(d).match(/port (\d+)/)[1])));
		const url = 'ws://127.0.0.1:' + port;
		let c = await login(url);
		assert.deepEqual(await c.next('LIST'), ['LIST', '', '']);
		c.send('KEEP', B + ',Steve');
		c.send('WANT', 'Notch');
		c.send('FRIENDS', ''); // an empty install must not wipe anything
		await c.close();
		c = await login(url);
		assert.deepEqual(await c.next('LIST'), ['LIST', B + ',Steve', 'notch']);
		c.send('DROP', B);
		c.send('UNWANT', 'notch');
		await c.close();
		c = await login(url);
		assert.deepEqual(await c.next('LIST'), ['LIST', '', '']);
		await c.close();
	} finally {
		server.kill();
	}
});
