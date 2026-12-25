// node --test relay/cloud/proof.test.mjs
import test from 'node:test';
import assert from 'node:assert';
import { generateKeyPairSync, sign } from 'node:crypto';
import { prove, text, official } from './proof.js';

const pair = () => generateKeyPairSync('rsa', { modulusLength: 2048 }), der = k => k.publicKey.export({ type: 'spki', format: 'der' });
const id = '12345678-9abc-4def-8123-456789abcdef', plain = id.replaceAll('-', ''), host = 'relay.test', nonce = 'ab'.repeat(20), now = Date.now();
const mojang = pair(), player = pair(), keys = { player: [der(mojang).toString('base64')], profile: [der(mojang).toString('base64')] };

function proof(o = {}) {
	const expires = o.expires ?? now + 1e6, key = der(o.player ?? player), head = Buffer.alloc(24);
	head.write(plain, 'hex');
	head.writeBigUInt64BE(BigInt(expires), 16);
	const profile = Buffer.from(JSON.stringify({ timestamp: o.time ?? now, profileId: o.profile ?? plain, profileName: 'Anna' })).toString('base64');
	const b = x => x.toString('base64');
	return ['PROOF', String(expires), b(key), b(sign('sha1', Buffer.concat([head, key]), (o.ca ?? mojang).privateKey)), b(sign('sha256', Buffer.from(text(o.host ?? host, o.nonce ?? nonce, id)), player.privateKey)), profile, b(sign('sha1', Buffer.from(profile), (o.ca2 ?? mojang).privateKey))];
}
const run = (o, who = id) => prove(proof(o), host, nonce, who, keys, now);

test('only jars the maker has run may connect', () => {
	assert.ok(official([], undefined));
	assert.ok(official(['a'], 'a'));
	assert.ok(!official(['a'], 'b'));
	assert.ok(!official(['a'], undefined));
});

test('real account gets in with the name Mojang signed', async () => assert.equal(await run(), 'Anna'));
for (const [name, o] of Object.entries({
	'key signed by somebody else': { ca: pair() }, 'profile signed by somebody else': { ca2: pair() }, 'old key': { expires: now - 1 }, 'old profile': { time: now - 2 * 86400000 },
	'profile of another player': { profile: 'f'.repeat(32) }, 'answer meant for another relay': { host: 'evil.test' }, 'answer to another question': { nonce: 'cd'.repeat(20) }, 'stolen key without its secret half': { player: pair() },
})) test('refused: ' + name, () => assert.rejects(run(o)));
test('refused: key of another account', () => assert.rejects(run({}, '22345678-9abc-4def-8123-456789abcdef')));
test('refused: broken input', () => assert.rejects(prove(['PROOF', '1', '%', '%', '%', '%', '%'], host, nonce, id, keys, now)));
