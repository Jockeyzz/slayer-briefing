import unittest

from datagen import spells, styles

MODULE = """
local p = {}
-- Combat type
local WeaponStyles = {
	['Melee'] = {
		['Accurate'] = {
			['Weapon Style'] = 'Accurate',
			['Experience'] = '[[File:Attack icon.png|alt=Attack|link=Attack]] [[File:Hitpoints icon.png|alt=Hitpoints]]',
			['Boost'] = '+3 Attack',
		},
		['Controlled'] = {
			['Weapon Style'] = 'Controlled',
			['Experience'] = '[[File:Attack icon.png]] [[File:Strength icon.png]]',
			['Boost'] = '+1 Attack, Strength, Defence',
		},
	},
	['Ranged'] = {
		['Accurate'] = { ['Weapon Style'] = 'Accurate', ['Experience'] = '', ['Boost'] = '+3 Ranged' },
	},
	['None'] = { ['Weapon Style'] = 'None', ['Experience'] = 'None', ['Boost'] = 'None' },
}

local WeaponTypes = {
	['Whip'] = {
		'Melee',
		{ 'Flick', 'Slash', WeaponStyles['Melee']['Accurate'] },
		{ 'Lash', 'Slash', WeaponStyles['Melee']['Controlled'] },
	},
	['Salamander'] = {
		'Multiple',
		{ 'Scorch', 'Slash', WeaponStyles['Melee']['Accurate'] },
		{ 'Flare', 'Standard', WeaponStyles['Ranged']['Accurate'] },
	},
	['Blaster'] = { 'None', { 'Explosive', 'Fires explosive round' } },
	['2h Sword'] = { 'Melee', { 'Block', 'None', WeaponStyles['None'] } }
}

function p.main(frame) return '{' end
"""


class StylesTest(unittest.TestCase):
	def test_parse_and_build(self):
		categories = styles.build(MODULE)
		self.assertEqual(sorted(categories), ["2H_SWORD", "BLASTER", "SALAMANDER", "WHIP"])
		whip = categories["WHIP"]
		self.assertEqual(whip["combat"], "MELEE")
		self.assertEqual(whip["styles"][0], {"name": "Flick", "attackType": "SLASH", "rangedType": None,
			"stance": "ACCURATE", "experience": ["ATTACK", "HITPOINTS"], "boost": {"ATTACK": 3},
			"boostRaw": "+3 Attack", "description": None})
		self.assertEqual(whip["styles"][1]["boost"], {"ATTACK": 1, "STRENGTH": 1, "DEFENCE": 1})
		self.assertEqual(categories["BLASTER"]["styles"][0]["description"], "Fires explosive round")
		self.assertEqual(categories["2H_SWORD"]["styles"][0]["attackType"], "NONE")

	def test_salamander_flare_has_no_boost(self):
		flare = styles.build(MODULE)["SALAMANDER"]["styles"][1]
		self.assertEqual((flare["attackType"], flare["rangedType"], flare["boost"]), ("RANGED", "STANDARD", {}))

	def test_parse_boost(self):
		self.assertEqual(styles.parse_boost("None"), {})
		self.assertEqual(styles.parse_boost("+2 Magic"), {"MAGIC": 2})
		with self.assertRaises(ValueError):
			styles.parse_boost("sometimes")

	def test_unknown_reference_fails(self):
		with self.assertRaises(styles.LuaError):
			styles.parse_local_tables("local WeaponStyles = { Missing['x'] }", ("WeaponStyles",))


COST = ('<span style="white-space:nowrap"><sup>7</sup>[[File:Air rune.png|Air|link=Air rune]]  '
	'<sup>10</sup>[[File:Fire rune.png|Fire|link=Fire rune]] <sup>1</sup>[[File:Wrath rune.png|Wrath|link=Wrath rune]]</span>')


class SpellsTest(unittest.TestCase):
	cache_items = {
		556: {"name": "Air rune", "geTradeable": True}, 11688: {"name": "Air rune", "geTradeable": False},
		554: {"name": "Fire rune", "geTradeable": True}, 21880: {"name": "Wrath rune", "geTradeable": True},
		13710: {"name": "Fire rune", "placeholder": True},
	}

	def test_parse_runes(self):
		self.assertEqual(spells.parse_runes(COST), [("Air rune", 7), ("Fire rune", 10), ("Wrath rune", 1)])

	def test_rune_id_prefers_grand_exchange_item(self):
		self.assertEqual(spells.item_id_by_name(self.cache_items, "Air rune"), 556)
		self.assertEqual(spells.item_id_by_name(self.cache_items, "Fire rune"), 554)

	def test_build(self):
		calc = [{"name": "Fire Surge", "max_hit": 24, "spellbook": "standard", "element": "fire"},
			{"name": "Bind", "max_hit": 0, "spellbook": "standard", "element": None},
			{"name": "Magic Dart", "max_hit": 0, "spellbook": "standard", "element": None}]
		rows = [{"page_name": "Fire Surge", "json": '{"level": "95", "slayerlevel": "", "cost": %s}' % _json(COST)},
			{"page_name": "Magic Dart", "json": '{"level": "50", "slayerlevel": "55", "cost": %s}' % _json(COST)}]
		rules = {"rules": [{"spells": {"name": "Magic Dart"}, "maxHitFormula": "MAGIC_DART",
			"requiredWeapons": [{"name": "Slayer's staff"}], "source": "https://example/magic-dart"}]}
		equipment = [{"id": 4170, "name": "Slayer's staff", "version": ""}]
		out, skipped = spells.build(calc, rows, self.cache_items, rules, equipment)
		self.assertEqual(skipped, ["Bind"])
		surge, dart = out
		self.assertEqual((surge["name"], surge["element"], surge["magicLevel"], surge["baseMaxHit"]), ("Fire Surge", "FIRE", 95, 24))
		self.assertEqual([r["itemId"] for r in surge["runes"]], [556, 554, 21880])
		self.assertEqual((dart["baseMaxHit"], dart["maxHitFormula"], dart["slayerLevel"], dart["requiredWeaponIds"]),
			(None, "MAGIC_DART", 55, [4170]))

	def test_rule_without_source_fails(self):
		calc = [{"name": "Fire Surge", "max_hit": 24, "spellbook": "standard", "element": "fire"}]
		rows = [{"page_name": "Fire Surge", "json": '{"level": "95", "cost": %s}' % _json(COST)}]
		with self.assertRaises(ValueError):
			spells.build(calc, rows, self.cache_items, {"rules": [{"spells": {"name": "Fire Surge"}, "multiTarget": True}]}, [])


def _json(text):
	import json
	return json.dumps(text)


if __name__ == "__main__":
	unittest.main()
