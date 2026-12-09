#!/usr/bin/env python3
"""Produce golden DPS fixtures by running the wiki DPS calculator as an oracle (docs/research/oracle.md).

Usage (from the repository root):
    python3 tools/oracle/golden.py tools/oracle/cases/core.json core
    python3 tools/oracle/golden.py --effects tools/oracle/cases/effects.json effects
    python3 tools/oracle/golden.py --effects --compact tools/oracle/cases/sweep.json effects

Reads a JSON list of cases, checks that every monster and item a case uses has the same stats in our bundled data
and in the oracle's data (otherwise the Java test and the oracle would compute different things), runs all cases
through one driver.js process and writes src/test/resources/golden/<prefix>-<group>.json per case group.

Case fields: group, name, skills (atk/str/def/ranged/magic/hp/prayer), equipment (slot -> item id), style,
styleStance? (upstream stance, to pick between same-named styles), spell?, potions? (upstream Potion names),
prayers? (upstream Prayer names), monster (our monster key), buffs? (upstream Player.buffs fields, --effects only;
onSlayerTask and inWilderness are always passed so the oracle's defaults never decide a case). Expected outputs are written next to each case and are
never edited by hand: re-run this script instead.
"""

import json
import os
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ORACLE = os.path.join(ROOT, "tools", "oracle")
UPSTREAM = os.path.join(ORACLE, ".cache", "osrs-dps-calc")
DATA = os.path.join(ROOT, "src", "main", "resources", "com", "slayercompanion", "data")
OUT = os.path.join(ROOT, "src", "test", "resources", "golden")

MONSTER_SKILLS = ("atk", "def", "hp", "magic", "ranged", "str")
MONSTER_DEFENCE = {"stab": "stab", "slash": "slash", "crush": "crush", "magic": "magic", "light": "light",
	"standard": "standard", "heavy": "heavy", "flatArmour": "flat_armour"}
ITEM_BONUSES = {"str": "str", "rangedStr": "ranged_str", "prayer": "prayer"}
# Effect tags a core case may carry: powered staves' built-in spells are core formulas; the others do nothing on
# their own (crystal bow without crystal armour, wilderness sceptres outside the Wilderness, the oracle's default).
CORE_EFFECTS = {"CRYSTAL_BOW", "WILDERNESS_MAGIC", "POWERED_TRIDENT_OF_THE_SEAS", "POWERED_TRIDENT_OF_THE_SWAMP",
	"POWERED_SANGUINESTI", "POWERED_TUMEKENS_SHADOW", "POWERED_WARPED_SCEPTRE", "POWERED_ACCURSED_SCEPTRE",
	"POWERED_THAMMARONS_SCEPTRE", "POWERED_EYE_OF_AYAK"}


def load(path):
	with open(path, encoding="utf-8") as f:
		return json.load(f)


def upstream_commit():
	return subprocess.check_output(["git", "-C", UPSTREAM, "rev-parse", "HEAD"], text=True).strip()


def check_monster(ours, theirs, effects=False):
	diffs = []
	for k in MONSTER_SKILLS:
		if ours["skills"][k] != theirs["skills"][k]:
			diffs.append("skill %s %s != %s" % (k, ours["skills"][k], theirs["skills"][k]))
	for k, uk in MONSTER_DEFENCE.items():
		if ours["defensive"][k] != theirs["defensive"].get(uk, 0):
			diffs.append("defence %s %s != %s" % (k, ours["defensive"][k], theirs["defensive"].get(uk)))
	if sorted(ours["attributes"]) != sorted(theirs["attributes"]):
		diffs.append("attributes %s != %s" % (ours["attributes"], theirs["attributes"]))
	if effects:
		mine = ours["weakness"]
		other = theirs.get("weakness")
		if (mine is None) != (other is None) or (mine and (mine["element"].lower() != other["element"].lower()
				or mine["percent"] != other["severity"])):
			diffs.append("weakness %s != %s" % (mine, other))
	elif ours["weakness"] is not None or theirs.get("weakness"):
		diffs.append("has an elemental weakness (an effect, not a core case)")
	return diffs


def check_item(ours, theirs, effects=False):
	diffs = []
	for k in ("stab", "slash", "crush", "magic", "ranged"):
		if ours["offensive"][k] != theirs["offensive"][k]:
			diffs.append("offence %s" % k)
	for k, uk in ITEM_BONUSES.items():
		if ours["bonuses"][k] != theirs["bonuses"][uk]:
			diffs.append("bonus %s" % k)
	# Ours stores magic damage in percent (calc magic_str / 10).
	if round(ours["bonuses"]["magicDmg"] * 10) != theirs["bonuses"]["magic_str"]:
		diffs.append("magic damage")
	if ours["speed"] != theirs["speed"]:
		diffs.append("speed")
	other = sorted(set(ours["effects"]) - CORE_EFFECTS)
	if other and not effects:
		diffs.append("has effect tags %s (not a core case)" % other)
	return diffs


def main(cases_path, prefix, effects=False, compact=False):
	cases = load(cases_path)
	monsters = {m["key"]: m for m in load(os.path.join(DATA, "monsters.json"))["monsters"]}
	items = {i["id"]: i for i in load(os.path.join(DATA, "equipment.json"))["items"]}
	up_monsters = load(os.path.join(UPSTREAM, "cdn", "json", "monsters.json"))
	up_items = {i["id"]: i for i in load(os.path.join(UPSTREAM, "cdn", "json", "equipment.json"))}

	problems = []
	inputs = []
	names = set()
	for case in cases:
		name = case["name"]
		if name in names:
			problems.append("%s: duplicate name" % name)
		names.add(name)
		monster = monsters.get(case["monster"])
		if monster is None:
			problems.append("%s: unknown monster key %s" % (name, case["monster"]))
			continue
		version = monster["version"] or ""
		theirs = [m for m in up_monsters if m["id"] == monster["npcIds"][0] and m["version"] == version]
		if len(theirs) != 1:
			problems.append("%s: oracle has %d monsters for %s" % (name, len(theirs), case["monster"]))
			continue
		problems += ["%s: monster %s" % (name, d) for d in check_monster(monster, theirs[0], effects)]
		equipment = case["equipment"]
		for slot, item_id in equipment.items():
			if item_id not in items or item_id not in up_items:
				problems.append("%s: item %d missing (ours %s, oracle %s)" % (
					name, item_id, item_id in items, item_id in up_items))
				continue
			if items[item_id]["slot"].lower() != slot:
				problems.append("%s: item %d is not a %s item" % (name, item_id, slot))
			problems += ["%s: item %d %s" % (name, item_id, d)
				for d in check_item(items[item_id], up_items[item_id], effects)]
		weapon = items.get(equipment.get("weapon"))
		if weapon and weapon["twoHanded"] and "shield" in equipment:
			problems.append("%s: two-handed weapon with a shield" % name)
		driver_input = {"skills": case["skills"], "equipment": equipment, "style": case["style"],
			"monsterId": monster["npcIds"][0], "monsterVersion": version}
		for key in ("styleStance", "spell", "potions", "prayers"):
			if key in case:
				driver_input[key] = case[key]
		if "buffs" in case and not effects:
			problems.append("%s: buffs need --effects" % name)
		if effects:
			# Written back into the fixture so the Java test reads the exact situation the oracle computed.
			case["buffs"] = dict({"onSlayerTask": False, "inWilderness": False}, **case.get("buffs", {}))
			driver_input["buffs"] = case["buffs"]
		inputs.append(driver_input)
	if problems:
		sys.exit("cases rejected:\n  " + "\n  ".join(problems))

	proc = subprocess.run(["node", os.path.join(ORACLE, "driver.js")], cwd=ROOT, check=True, text=True,
		input="".join(json.dumps(i) + "\n" for i in inputs), capture_output=True)
	outputs = [json.loads(line) for line in proc.stdout.splitlines() if line.strip()]
	if len(outputs) != len(cases):
		sys.exit("driver returned %d results for %d cases:\n%s" % (len(outputs), len(cases), proc.stderr))
	errors = ["%s: %s" % (c["name"], o["error"]) for c, o in zip(cases, outputs) if "error" in o]
	if errors:
		sys.exit("oracle errors:\n  " + "\n  ".join(errors))

	header = {
		"oracle": {"repository": "https://github.com/weirdgloop/osrs-dps-calc", "commit": upstream_commit()},
		"dataDpsCalcCommit": load(os.path.join(DATA, "data-version.json"))["sources"]["dpsCalcCommit"],
		"generatedBy": "python3 tools/oracle/golden.py %s%s%s %s" % ("--effects " if effects else "",
			"--compact " if compact else "", os.path.relpath(cases_path, ROOT), prefix),
		"note": "Generated; never edit expected values. Monster and item stats were checked equal in both data sets.",
	}
	groups = {}
	for case, out in zip(cases, outputs):
		entry = dict(case)
		entry["expected"] = {
			"maxHit": out["maxHit"],
			"accuracy": out["accuracy"],
			"dps": out["dps"],
			"attackSpeed": out["attackSpeed"],
			"attackRoll": out["maxAttackRoll"],
			"defenceRoll": out["npcDefRoll"],
			"oracleStyle": out["style"],
		}
		groups.setdefault(case["group"], []).append(entry)
	os.makedirs(OUT, exist_ok=True)
	for group, entries in sorted(groups.items()):
		path = os.path.join(OUT, "%s-%s.json" % (prefix, group))
		doc = dict(header, cases=entries)
		with open(path, "w", encoding="utf-8") as f:
			if compact:
				# One case per line keeps a large sweep reviewable in diffs without indenting every field.
				head = dict(doc)
				del head["cases"]
				f.write(json.dumps(head, sort_keys=True)[:-1] + ', "cases": [\n')
				f.write(",\n".join(json.dumps(e, sort_keys=True) for e in entries) + "\n]}\n")
			else:
				f.write(json.dumps(doc, indent=1, sort_keys=True) + "\n")
		print("wrote %s (%d cases)" % (os.path.relpath(path, ROOT), len(entries)))


if __name__ == "__main__":
	flags = [a for a in sys.argv[1:] if a.startswith("--")]
	args = [a for a in sys.argv[1:] if not a.startswith("--")]
	if len(args) != 2 or set(flags) - {"--effects", "--compact"}:
		sys.exit(__doc__)
	main(os.path.abspath(args[0]), args[1], "--effects" in flags, "--compact" in flags)
