// node --test link.test.mjs - Discord linking: code from the bot, typed in the game, checked, limited.
import { test } from 'node:test';
import assert from 'node:assert';
import { spawn } from 'node:child_process';

test('link a Discord account to a game name', async () => {
	const server = spawn(process.execPath, ['local.mjs'], { cwd: import.meta.dirname });
	try {
		const port = await new Promise(r => server.stdout.on('data', d => r(String(d).match(/port (\d+)/)[1])));
		const call = (path, body, auth) => fetch(`http://127.0.0.1:${port}${path}`, { method: 'POST', body: JSON.stringify(body), headers: auth ? { authorization: 'Bearer local-test-secret' } : {} });
		assert.strictEqual((await call('/api/link/start', { id: '123456789012345678' })).status, 401, 'the bot needs the secret');
		const start = await (await call('/api/link/start', { id: '123456789012345678', tag: 'felix' }, true)).json();
		assert.match(start.code, /^[A-Z2-9]{6}$/);
		assert.strictEqual((await call('/api/link/confirm', { name: 'Alex', code: 'ZZZZZZ' })).status, 400, 'wrong code');
		const ok = await call('/api/link/confirm', { name: 'Alex', code: start.code.toLowerCase() });
		assert.strictEqual(ok.status, 200, 'the code is accepted in small letters too');
		assert.strictEqual((await call('/api/link/confirm', { name: 'Alex', code: start.code })).status, 400, 'a code works once');
		const me = await (await fetch(`http://127.0.0.1:${port}/api/player/Alex`)).json();
		assert.strictEqual(me[0].discord, 'felix');
		const by = await (await call('/api/link/lookup', { id: '123456789012345678' }, true)).json();
		assert.strictEqual(by.name, 'Alex');
		const again = await (await call('/api/link/start', { id: '999999999999999999', tag: 'other' }, true)).json();
		const stolen = await (await call('/api/link/confirm', { name: 'Alex', code: again.code })).json();
		assert.strictEqual(stolen.reason, 'linked', 'a linked name cannot be taken over');
		await call('/api/link/remove', { id: '123456789012345678' }, true);
		assert.strictEqual((await (await fetch(`http://127.0.0.1:${port}/api/player/Alex`)).json())[0].discord, undefined);
		for (let i = 0; i < 10; i++) await call('/api/link/confirm', { name: 'Bob', code: 'AAAAAA' });
		assert.strictEqual((await call('/api/link/confirm', { name: 'Bob', code: 'AAAAAA' })).status, 429, 'tries per address are limited');
		assert.strictEqual((await fetch(`http://127.0.0.1:${port}/internal/players?names=Alex`)).status, 404, 'hub routes are closed to the internet');
	} finally {
		server.kill();
	}
});
