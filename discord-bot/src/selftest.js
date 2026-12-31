// Offline self-test for the link filter and module loading. Run: npm test
const assert = require('assert');
const { badHost } = require('./util');

assert.strictEqual(badHost('Get it: https://modrinth.com/project/atomic-client'), null);
assert.strictEqual(badHost('https://atomic-relay.felixfgf-live.workers.dev/'), null);
assert.strictEqual(badHost('https://atomic-mc.netlify.app/foo'), null);
assert.strictEqual(badHost('https://cdn.discordapp.com/attachments/1/2/a.png'), null);
assert.strictEqual(badHost('hello, version 1.21.11 works'), null);
assert.strictEqual(badHost('https://evil-atomic.com/client.jar'), 'evil-atomic.com');
assert.strictEqual(badHost('https://modrinth.com.evil.xyz/x'), 'modrinth.com.evil.xyz');
assert.strictEqual(badHost('discord.gg/abcd'), 'discord.gg');
assert.strictEqual(badHost('free on free-client.net/dl'), 'free-client.net');
assert.strictEqual(badHost('https://mclo.gs/abc123'), 'mclo.gs');
assert.strictEqual(badHost('https://mclo.gs/abc123', ['mclo.gs']), null);

// Creator form format check (no Discord needed).
const { validateCreatorForm } = require('./support');
const ok = { name: 'Steve_99', tiktok: '@steve.99', clip: 'https://www.tiktok.com/@steve.99/video/123' };
assert.strictEqual(validateCreatorForm(ok), null);
assert.strictEqual(validateCreatorForm({ ...ok, name: 'a' }), 'Minecraft name must be 2 to 16 characters: letters, digits or underscore.');
assert.strictEqual(validateCreatorForm({ ...ok, name: 'Steve-Bad' }) !== null, true);
assert.strictEqual(validateCreatorForm({ ...ok, tiktok: 'steve' }) !== null, true);
assert.strictEqual(validateCreatorForm({ ...ok, clip: 'https://evil.example/@steve.99' }) !== null, true);
assert.strictEqual(validateCreatorForm({ ...ok, clip: 'https://vm.tiktok.com/ZMabc/' }), null);
assert.strictEqual(validateCreatorForm({ ...ok, clip: 'https://tiktok.com/@example/video/1234567890123456789' }), null);
assert.strictEqual(validateCreatorForm({ ...ok, clip: 'https://www.tiktok.com/@example/video/1234567890123456789?is_from=x' }), null);
assert.notStrictEqual(validateCreatorForm({ ...ok, clip: 'https://www.tiktok.com/@felixfgf/photo/123' }), null);

// Automod
const { classify, stepFor, reportHtml } = require('./automod');
const c = (content, extra = {}) => classify({ userId: 'u' + Math.random(), content, ...extra });
assert.strictEqual(c('hello, 1.21.11 is out'), null);
assert.strictEqual(c('join https://dsc.gg/atomic-client'), null);
assert.strictEqual(c('https://tenor.com/view/x'), null);
assert.strictEqual(c('dsc.gg/atomic-client dsc.gg/other').hard, true);
assert.strictEqual(c('discord.gg/abc').hard, true);
assert.strictEqual(c('dsc.gg/atomic-client-fake').hard, true);
assert.strictEqual(c('play.example.net').hard, false);
assert.strictEqual(c('hi', { mentions: 6 }).hard, true);
assert.strictEqual([1, 2, 3, 4].map(() => classify({ userId: 'same', content: 'buy', now: 1000 })).pop().hard, true);
// Minor breaks never go past 1 hour. Only the 5th serious one bans.
assert.strictEqual(stepFor(1, 0).action, 'warn');
assert.strictEqual(stepFor(9, 0).label, '1 hour timeout');
assert.strictEqual(stepFor(9, 4).label, '24 hour timeout');
assert.strictEqual(stepFor(5, 5).action, 'ban');
// The report is opened in a browser, so user text must be escaped.
assert.strictEqual(reportHtml('t', '1', [{ t: 0, reason: '<script>', channel: 'c', msg: '<b>' }], 'a').includes('<script>'), false);
// Player card numbers follow the relay formula.
const { progressOf } = require('./card');
assert.deepStrictEqual([progressOf({ level: 2, xp: 50 }).into, progressOf({ level: 2, xp: 50 }).need], [25, 75]);

const cfg = require('./config');
assert.ok(cfg.CH.beta && cfg.TICKET_CAT.beta && cfg.ROLES.beta);
assert.strictEqual(typeof require('./support').betaAccept, 'function');

const { parseBuild } = require('./beta');
assert.deepStrictEqual(parseBuild('1.0.0-beta.3 https://x.y/a.jar'), { link: 'https://x.y/a.jar', version: '1.0.0-beta.3' });
assert.strictEqual(parseBuild('no link'), null);

const bugreport = require('./bugreport');
const bugHtml = bugreport.renderHtml([{ title: 'x', type: 'bug', reporter: '1', created: new Date(0), items: [{ who: 'a', time: new Date(0), text: '<b>hi</b>', files: [] }] }]);
assert.ok(bugHtml.includes('&lt;b&gt;hi&lt;/b&gt;') && !bugHtml.includes('<b>hi</b>'));

['./config', './util', './setup', './support', './modrinth', './beta', './bugreport', './forum'].forEach((f) => require(f));
const { badTagIds } = require('./forum');
assert.deepStrictEqual(badTagIds(['a', 'm1', 'm2'], new Set(['m1', 'm2']), 'm2'), ['m1']);
const { legalPriority } = require('./support');
assert.ok(legalPriority({ what: 'no link', proof: '', reason: '' }).startsWith('can wait'));
assert.ok(legalPriority({ what: 'https://a.b/x', proof: 'https://c.d/y', reason: 'personal data' }).startsWith('EXTREME'));
const moderation = require('./moderation');
assert.ok(moderation.check('asdfghjkl'));
assert.ok(moderation.check('aaaaaaaaaa'));
assert.ok(moderation.check('xq zv kp wr bn tm'));
assert.strictEqual(moderation.check('this bug is so annoying, fix it pls'), null);
assert.strictEqual(moderation.check('strengths and rhythms'), null);
assert.ok(moderation.check('you are a faggot'));
require('./betasync').selfTest().then(() => console.log('Self-test ok'), (e) => { console.error(e); process.exit(1); });
