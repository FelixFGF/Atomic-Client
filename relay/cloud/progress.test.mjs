// node --test progress.test.mjs - XP rate limits, levels and the pass tier.
import { test } from 'node:test';
import assert from 'node:assert';
import { readFileSync } from 'node:fs';
import { OWNER_NAME, award, blank, claim, level, tier, view, RULES, TIERS, TIER_XP, STAR_XP, prestige } from './progress.js';

const T0 = Date.UTC(2026, 11, 10, 12);

test('discord XP: one award a minute, 25 at most', () => {
	const p = blank();
	assert.strictEqual(award(p, 'discord', 1000, T0), 25);
	assert.strictEqual(award(p, 'discord', 5, T0 + 30_000), 0); // too fast
	assert.strictEqual(award(p, 'discord', 5, T0 + 60_000), 5);
	assert.strictEqual(p.xp, 30);
});

test('daily limit stops an award', () => {
	const p = blank();
	let now = T0, total = 0;
	for (let i = 0; i < 100; i++, now += 61_000) total += award(p, 'discord', 25, now);
	assert.strictEqual(total, RULES.discord.daily);
	assert.strictEqual(award(p, 'discord', 25, T0 + 24 * 3600_000), 25); // next day it works again
});

test('unknown source and bad amounts give nothing', () => {
	const p = blank();
	for (const [s, a] of [['cheat', 10], ['discord', 0], ['discord', -5], ['discord', NaN], ['discord', Infinity]]) assert.strictEqual(award(p, s, a, T0), 0);
	assert.strictEqual(p.xp, 0);
});

test('level and tier', () => {
	assert.strictEqual(level(0), 1);
	assert.strictEqual(level(100), 3);
	assert.strictEqual(tier(TIER_XP - 1), 0);
	assert.strictEqual(tier(TIER_XP), 1);
	assert.strictEqual(tier(1e9), TIERS);
});

test('the Journey is never reset and goes on with stars', () => {
	const p = blank();
	for (let day = 0; day < TIER_XP / 100; day++) award(p, 'task', 100, T0 + day * 86_400_000);
	const years = T0 + 900 * 86_400_000;
	award(p, 'task', 1, years);
	assert.strictEqual(p.seasonXp, TIER_XP + 1);
	assert.strictEqual(view('A', p).tier, 1);
	assert.strictEqual(view('A', p).prestige, undefined);
	p.seasonXp = TIERS * TIER_XP + 2 * STAR_XP;
	assert.strictEqual(view('A', p).tier, TIERS);
	assert.strictEqual(prestige(p.seasonXp), 2);
	assert.strictEqual(view('A', p).seasonXp, p.seasonXp); // a star costs nothing
});

test('kills: 10 at most, 1.5 seconds apart', () => {
	const p = blank();
	assert.strictEqual(award(p, 'kill', 500, T0), 10);
	assert.strictEqual(award(p, 'kill', 3, T0 + 1000), 0);
	assert.strictEqual(award(p, 'kill', 3, T0 + 1600), 3);
});

test('claimed rewards are kept once and only with a plain name', () => {
	const p = blank();
	assert.strictEqual(claim(p, 'Top hat'), true);
	assert.strictEqual(claim(p, 'Top hat'), false);
	assert.strictEqual(claim(p, '<script>'), false);
	assert.deepStrictEqual(view('Alex', p, T0).claimed, ['Top hat']);
});

test('the Journey: 150 rewards or more, 1 to 100, every one can be claimed and kept', () => {
	const { journey, pass } = JSON.parse(readFileSync(new URL('site/catalog.json', import.meta.url), 'utf8')), p = blank(), list = journey.rewards;
	assert.ok(list.length >= 150, list.length);
	for (const r of list) {
		assert.ok(r.tier >= 1 && r.tier <= TIERS && ['free', 'premium'].includes(r.track), JSON.stringify(r));
		assert.ok(/^[A-Za-z0-9 ._'-]{1,24}$/.test(r.name), r.name);
		assert.ok(claim(p, (['emote', 'car'].includes(r.type) ? r.type + '.' : '') + r.name), 'twice or refused: ' + r.name);
	}
	for (const id of ['gt3', 'm5', 'agera', 'sls']) assert.ok(list.some(r => r.type === 'car' && r.name === id), id);
	for (const o of pass.rewards) assert.ok(list.some(r => r.type === o.type && r.name === o.name && r.tier === o.tier), 'kept (the track may change, what is owned stays owned): ' + o.name);
	for (const w of JSON.parse(readFileSync(new URL('../../docs/new-wear.json', import.meta.url), 'utf8'))) assert.ok(list.some(r => r.type === w.type && r.name === w.name), w.name);
});

test('the view tells what was earned today, by source, and nothing of yesterday', () => {
	const p = blank();
	award(p, 'play', 10, T0);
	assert.deepStrictEqual(view('A', p, T0).today, { play: 10 });
	assert.strictEqual(view('A', p, T0 + 24 * 3600_000).today, undefined);
});

test('quests: only today\'s, once, never above the limit, not too fast, inside the daily cap', async () => {
	const { questAward, dailyQuests, weeklyQuests, blank, day } = await import('./progress.js');
	const now = Date.UTC(2026, 11, 31, 12), d = day(now), [a, b, c] = dailyQuests(d), [w] = weeklyQuests(d);
	assert.strictEqual(new Set(dailyQuests(d)).size, 3);
	const p = blank();
	assert.strictEqual(questAward(p, `d${(a + 1) % 25 === b || (a + 1) % 25 === c ? (a + 2) % 25 : (a + 1) % 25}`, 33, now), 0, 'not a quest of today');
	assert.strictEqual(questAward(p, `d${a}`, 9999, now), 33, 'amount cut to the limit');
	assert.strictEqual(questAward(p, `d${a}`, 33, now + 60_000), 0, 'only once');
	assert.strictEqual(questAward(p, `d${b}`, 33, now + 5_000), 0, 'too fast');
	assert.strictEqual(questAward(p, `d${b}`, 33, now + 60_000), 33);
	assert.strictEqual(questAward(p, `d${c}`, 33, now + 120_000), 33);
	assert.strictEqual(questAward(p, `w${w}`, 100, now + 180_000), 100, 'weekly has its own cap');
	assert.strictEqual(questAward(p, 'x1', 10, now), 0);
	assert.strictEqual(questAward(p, `d${a}`, -5, now + 86_400_000 * 0), 0);
});

test('only the maker is marked as owner', () => {
	assert.equal(view(OWNER_NAME, blank()).owner, true);
	assert.equal(view('SomebodyElse', blank()).owner, undefined);
});
