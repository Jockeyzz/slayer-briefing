"""Checks the committed curated files against the committed generated data (no network)."""

import json
import os
import re
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
CURATED = os.path.join(ROOT, "data", "curated")
DATA = os.path.join(ROOT, "src", "main", "resources", "com", "slayercompanion", "data")
FORMULAS = os.path.join(ROOT, "docs", "research", "dps-formulas.md")


def load(path):
	with open(path, "r", encoding="utf-8") as f:
		return json.load(f)


class CuratedEffectsTest(unittest.TestCase):
	@classmethod
	def setUpClass(cls):
		cls.effects = load(os.path.join(CURATED, "equipment-effects.json"))["effects"]
		cls.items = load(os.path.join(DATA, "equipment.json"))["items"]
		with open(FORMULAS, "r", encoding="utf-8") as f:
			cls.formulas = f.read()

	def test_every_effect_has_a_wiki_source(self):
		for entry in self.effects:
			self.assertRegex(entry.get("source", ""), r"^https://oldschool\.runescape\.wiki/w/", entry["effect"])

	def test_every_effect_is_on_an_item(self):
		tagged = {e for item in self.items for e in item["effects"]}
		for entry in self.effects:
			self.assertIn(entry["effect"], tagged, entry["effect"])

	def test_every_effect_is_defined_in_dps_formulas(self):
		section = self.formulas[self.formulas.index("## 10. Effect identifiers"):]
		defined = set(re.findall(r"^\| `([A-Z0-9_]+)` \|", section, re.MULTILINE))
		used = {entry["effect"] for entry in self.effects}
		self.assertEqual(used - defined, set())


class CuratedOverridesTest(unittest.TestCase):
	def test_every_override_has_source_and_reason(self):
		for override in load(os.path.join(CURATED, "equipment-requirements-overrides.json"))["overrides"]:
			self.assertTrue(override.get("source", "").startswith("https://oldschool.runescape.wiki/w/"), override)
			self.assertTrue(override.get("reason"), override)
			self.assertIn(override["mode"], ("add", "replace"))

	def test_every_spell_rule_has_source(self):
		for rule in load(os.path.join(CURATED, "spell-rules.json"))["rules"]:
			self.assertTrue(rule.get("source", "").startswith("https://oldschool.runescape.wiki/w/"), rule)


class GeneratedEquipmentTest(unittest.TestCase):
	@classmethod
	def setUpClass(cls):
		data = load(os.path.join(DATA, "equipment.json"))
		cls.items = {i["id"]: i for i in data["items"]}
		cls.variants = data["variants"]
		cls.styles = load(os.path.join(DATA, "weapon-styles.json"))["categories"]

	def test_variants_point_at_items(self):
		for variant, canonical in self.variants.items():
			self.assertIn(canonical, self.items, variant)

	def test_weapon_categories_have_styles(self):
		for item in self.items.values():
			if item["weaponCategory"] is not None:
				self.assertIn(item["weaponCategory"], self.styles, item["name"])

	def test_requirements_are_list_or_unknown(self):
		for item in self.items.values():
			self.assertTrue(item["requirements"] == "unknown" or isinstance(item["requirements"], list), item["name"])
			if item["requirements"] == "unknown":
				self.assertIsNotNone(item["requirementCandidates"], item["name"])

	def test_known_items(self):
		whip = self.items[4151]
		self.assertEqual((whip["slot"], whip["weaponCategory"], whip["speed"]), ("WEAPON", "WHIP", 4))
		self.assertEqual(whip["requirements"], [{"type": "skill", "skill": "ATTACK", "level": 70, "boostable": False}])
		self.assertIn("SLAYER_HELM_I", self.items[11865]["effects"])
		self.assertEqual(self.items[12018]["effects"], ["SALVE_EI"])
		self.assertEqual(self.variants["12773"], 4151)   # Volcanic abyssal whip -> Abyssal whip


if __name__ == "__main__":
	unittest.main()
