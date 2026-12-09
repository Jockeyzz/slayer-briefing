// Test-oracle DRIVER for weirdgloop/osrs-dps-calc (GPL). This file is NOT a port:
// it contains no calculation logic. It only loads the upstream TypeScript from the
// gitignored clone in .cache/osrs-dps-calc and calls it. See docs/research/oracle.md.
//
// Protocol: one JSON object per stdin line -> one JSON object per stdout line.
// In:  {"skills":{atk,str,def,ranged,magic,hp,prayer}, "boosts":{...}?, "potions":["SUPER_COMBAT",...]?,
//       "prayers":["PIETY",...]?,
//       "equipment":{"weapon":4151,...}, "style":"Lash"?, "monsterId":415, "monsterVersion":"Standard"?,
//       "styleStance":"Autocast"?, "buffs":{"onSlayerTask":true,...}?, "spell":"Fire Surge"?}
// Out: {"dps","maxHit","accuracy","attackSpeed","maxAttackRoll","npcDefRoll","style"} or {"error"}
'use strict';
const path = require('path');
const Module = require('module');
const readline = require('readline');

const REPO = path.join(__dirname, '.cache', 'osrs-dps-calc');
const SRC = path.join(REPO, 'src');
const reqRepo = Module.createRequire(path.join(REPO, 'package.json'));

reqRepo('ts-node').register({
	transpileOnly: true,
	project: path.join(REPO, 'tsconfig.json'),
	compilerOptions: { module: 'commonjs', jsx: 'react' },
});

// Resolve the repo's "@/..." path alias; stub image/css imports (UI-only assets).
const origResolve = Module._resolveFilename;
Module._resolveFilename = function (request, ...rest)
{
	if (request.startsWith('@/'))
	{
		request = path.join(SRC, request.slice(2));
	}
	return origResolve.call(this, request, ...rest);
};
for (const ext of ['.png', '.jpg', '.webp', '.svg', '.css'])
{
	Module._extensions[ext] = (m) => { m.exports = {}; };
}

const { createEmptyPlayer } = reqRepo('./src/state/PlayerStore');
const { getMonsters, INITIAL_MONSTER_INPUTS } = reqRepo('./src/lib/Monsters');
const { calculateAttackSpeed, calculateEquipmentBonusesFromGear } = reqRepo('./src/lib/Equipment');
const { getCombatStylesForCategory, PotionMap } = reqRepo('./src/utils');
const Potion = reqRepo('./src/enums/Potion').default;
const { Prayer } = reqRepo('./src/enums/Prayer');
const { spells } = reqRepo('./src/types/Spell');
const PlayerVsNPCCalc = reqRepo('./src/lib/PlayerVsNPCCalc').default;
const equipment = reqRepo('./cdn/json/equipment.json');
const monsters = getMonsters();

function run(input)
{
	const monsterBase = monsters.find((m) => m.id === input.monsterId
		&& (!input.monsterVersion || m.version === input.monsterVersion));
	if (!monsterBase) throw new Error(`monster ${input.monsterId} not found`);
	const monster = { ...monsterBase, inputs: { ...INITIAL_MONSTER_INPUTS, ...(input.monsterInputs || {}) } };
	monster.monsterCurrentHp = monster.monsterCurrentHp || monster.skills.hp;

	const player = createEmptyPlayer();
	Object.assign(player.skills, input.skills || {});
	Object.assign(player.boosts, input.boosts || {});
	// Potions are applied with upstream's own boost functions (the largest boost per skill, as its store does), so
	// our Potion formulas are checked against theirs rather than copied into this driver.
	for (const name of input.potions || [])
	{
		if (Potion[name] === undefined) throw new Error(`potion ${name} unknown`);
		const result = PotionMap[Potion[name]].calculateFn(player.skills);
		for (const [skill, boost] of Object.entries(result))
		{
			player.boosts[skill] = Math.max(player.boosts[skill] || 0, boost);
		}
	}
	Object.assign(player.buffs, input.buffs || {});
	player.prayers = (input.prayers || []).map((p) => Prayer[p]);
	for (const [slot, id] of Object.entries(input.equipment || {}))
	{
		const piece = equipment.find((e) => e.id === id);
		if (!piece) throw new Error(`item ${id} not found`);
		player.equipment[slot] = piece;
	}
	const styles = getCombatStylesForCategory(player.equipment.weapon ? player.equipment.weapon.category : 'Unarmed');
	// Several styles can share a name (a staff's "Spell" styles); styleStance picks one by its upstream stance.
	player.style = input.style
		? styles.find((s) => s.name === input.style && (!input.styleStance || s.stance === input.styleStance))
		: styles[0];
	if (!player.style)
	{
		throw new Error(`style ${input.style} not available: ${styles.map((s) => `${s.name}/${s.stance}`)}`);
	}
	if (input.spell) player.spell = spells.find((s) => s.name === input.spell);

	Object.assign(player, calculateEquipmentBonusesFromGear(player, monster));
	player.attackSpeed = calculateAttackSpeed(player, monster);

	const calc = new PlayerVsNPCCalc(player, monster, { loadoutName: 'oracle' });
	return {
		dps: calc.getDps(),
		maxHit: calc.getDistribution().getMax(),
		accuracy: calc.getHitChance(),
		attackSpeed: player.attackSpeed,
		maxAttackRoll: calc.getMaxAttackRoll(),
		npcDefRoll: calc.getNPCDefenceRoll(),
		style: player.style,
	};
}

const rl = readline.createInterface({ input: process.stdin });
rl.on('line', (line) =>
{
	if (!line.trim()) return;
	let out;
	try
	{
		out = run(JSON.parse(line));
	}
	catch (e)
	{
		out = { error: String(e && e.message ? e.message : e) };
	}
	process.stdout.write(JSON.stringify(out) + '\n');
});
