// node --test progress.test.mjs - XP rate limits, levels and the pass tier.
import { test } from 'node:test';
import assert from 'node:assert';
import { award, blank, claim, level, tier, view, RULES, TIERS, TIER_XP, SEASON_DAYS } from './progress.js';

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

test('a new season restarts the pass and keeps the level', () => {
	const p = blank();
	for (let day = 0; day < TIER_XP / 100; day++) award(p, 'task', 100, T0 + day * 86_400_000);
	assert.strictEqual(view('A', p, T0 + 5 * 86_400_000).tier, 1);
	const later = T0 + (SEASON_DAYS + 6) * 86_400_000;
	assert.strictEqual(view('A', p, later).tier, 0);
	assert.strictEqual(view('A', p, later).xp, TIER_XP);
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
