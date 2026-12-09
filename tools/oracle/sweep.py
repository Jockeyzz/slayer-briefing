#!/usr/bin/env python3
"""Write tools/oracle/cases/sweep.json: every bundled monster whose stats equal the oracle's, attacked by one plain
melee, ranged and magic loadout (plus the spell of its elemental weakness), with no effect items and off task.

The sweep finds monster-side rules (immunities, damage reductions, weaknesses) that the core formulas miss: every case
must match the oracle or be explained in src/main/java/com/slayercompanion/combat/UNSUPPORTED.md.

Usage (from the repository root), then generate the fixture:
    python3 tools/oracle/sweep.py
    python3 tools/oracle/golden.py --effects --compact tools/oracle/cases/sweep.json effects
"""

import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import golden  # noqa: E402

SKILLS = {"atk": 99, "str": 99, "def": 99, "ranged": 99, "magic": 99, "hp": 99, "prayer": 99}
LOADOUTS = [
	("melee", {"weapon": 4151}, {"style": "Lash"}),  # Abyssal whip
	("ranged", {"weapon": 9185, "ammo": 9144}, {"style": "Rapid"}),  # Rune crossbow, runite bolts
	("magic", {"weapon": 1387}, {"style": "Spell", "styleStance": "Autocast", "spell": "Fire Surge"}),
]
WEAKNESS_SPELL = {"AIR": "Wind Surge", "WATER": "Water Surge", "EARTH": "Earth Surge"}


def main():
	monsters = golden.load(os.path.join(golden.DATA, "monsters.json"))["monsters"]
	up = golden.load(os.path.join(golden.UPSTREAM, "cdn", "json", "monsters.json"))
	cases = []
	skipped = 0
	for m in monsters:
		version = m["version"] or ""
		theirs = [t for t in up if t["id"] == m["npcIds"][0] and t["version"] == version]
		if len(theirs) != 1 or golden.check_monster(m, theirs[0], effects=True):
			skipped += 1
			continue
		runs = list(LOADOUTS)
		element = (m["weakness"] or {}).get("element")
		if element in WEAKNESS_SPELL:
			runs.append(("magic", {"weapon": 1387},
				{"style": "Spell", "styleStance": "Autocast", "spell": WEAKNESS_SPELL[element]}))
		for group, equipment, extra in runs:
			case = {"group": "sweep", "name": "%s|%s" % (m["key"], extra.get("spell", group)), "monster": m["key"],
				"skills": SKILLS, "equipment": equipment}
			case.update(extra)
			cases.append(case)
	path = os.path.join(golden.ORACLE, "cases", "sweep.json")
	with open(path, "w", encoding="utf-8") as f:
		f.write("[\n" + ",\n".join(json.dumps(c, sort_keys=True) for c in cases) + "\n]\n")
	print("wrote %s: %d cases, %d of %d monsters skipped (stats differ from the oracle's or no unique match)"
		% (os.path.relpath(path, golden.ROOT), len(cases), skipped, len(monsters)))


if __name__ == "__main__":
	main()
