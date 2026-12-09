import unittest

from datagen import equipment, selectors, wikireqs


def calc_record(item_id, name, version="", slot="weapon", category="Whip", stats=0):
	return {"id": item_id, "name": name, "version": version, "slot": slot, "speed": 4, "category": category,
		"isTwoHanded": False,
		"bonuses": {"str": stats, "ranged_str": 0, "magic_str": 0, "prayer": 0},
		"offensive": {"stab": 0, "slash": stats, "crush": 0, "magic": 0, "ranged": 0},
		"defensive": {"stab": 0, "slash": 0, "crush": 0, "magic": 0, "ranged": 0}}


def skill(name, level):
	return {"type": "skill", "skill": name, "level": level, "boostable": False}


class CacheLevelsTest(unittest.TestCase):
	def test_two_pairs(self):
		# Ahrim's staff in the cache: 434=6 (Magic), 435=0 (Attack), 436=70, 437=70.
		self.assertEqual(equipment.cache_levels({"434": 6, "435": 0, "436": 70, "437": 70}),
			({"MAGIC": 70, "ATTACK": 70}, None))

	def test_no_params_is_empty_not_unknown(self):
		self.assertEqual(equipment.cache_levels({}), ({}, None))

	def test_level_without_skill_is_a_problem(self):
		levels, problem = equipment.cache_levels({"436": 62})
		self.assertIsNone(levels)
		self.assertIn("incomplete", problem)

	def test_unknown_skill_index_is_a_problem(self):
		levels, problem = equipment.cache_levels({"434": 99, "436": 1})
		self.assertIsNone(levels)
		self.assertIn("unknown", problem)

	def test_skill_order_matches_runelite(self):
		self.assertEqual(equipment.SKILLS[0], "ATTACK")
		self.assertEqual(equipment.SKILLS[4], "RANGED")
		self.assertEqual(equipment.SKILLS[6], "MAGIC")
		self.assertEqual(equipment.SKILLS[18], "SLAYER")


class CombineTest(unittest.TestCase):
	def test_agreeing_sources(self):
		self.assertEqual(equipment.combine({"ATTACK": 70}, {"ATTACK": 70}), ({"ATTACK": 70}, "cache+wiki"))

	def test_wiki_superset_wins(self):
		# Boots of brimstone: cache lacks Ranged 70 and Slayer 44 that the page states.
		cache = {"DEFENCE": 70, "MAGIC": 70}
		wiki = {"DEFENCE": 70, "MAGIC": 70, "RANGED": 70, "SLAYER": 44}
		self.assertEqual(equipment.combine(cache, wiki), (wiki, "wiki"))

	def test_conflict_is_unknown(self):
		self.assertEqual(equipment.combine({"CRAFTING": 66}, {"ATTACK": 30, "MAGIC": 30}), (None, "conflict"))

	def test_single_sources_and_none(self):
		self.assertEqual(equipment.combine({"ATTACK": 60}, {}), ({"ATTACK": 60}, "cache"))
		self.assertEqual(equipment.combine({}, {"ATTACK": 60}), ({"ATTACK": 60}, "wiki"))
		self.assertEqual(equipment.combine({}, {}), ({}, "none"))

	def test_level_one_is_ignored(self):
		self.assertEqual(equipment.combine({"RANGED": 70, "DEFENCE": 1}, {"RANGED": 70}), ({"RANGED": 70}, "cache+wiki"))

	def test_inconsistent_cache(self):
		self.assertEqual(equipment.combine(None, {}), (None, "conflict"))
		self.assertEqual(equipment.combine(None, {"MAGIC": 50}), ({"MAGIC": 50}, "wiki"))

	def test_to_requirements_order_and_combat(self):
		self.assertEqual(equipment.to_requirements({"MAGIC": 70, "ATTACK": 70, "COMBAT": 40}),
			[skill("ATTACK", 70), skill("MAGIC", 70), {"type": "combat", "level": 40}])


class WikiTextTest(unittest.TestCase):
	def test_linked_levels(self):
		text = "The '''abyssal tentacle''' is a [[weapon]] which requires 75 [[Attack]] to wield."
		self.assertEqual(wikireqs.extract(text, "Abyssal tentacle"), {"ATTACK": 75})

	def test_plain_words_and_lists(self):
		self.assertEqual(wikireqs.extract("It requires 50 Attack and 50 Magic to wield."), {"ATTACK": 50, "MAGIC": 50})
		self.assertEqual(wikireqs.extract(
			"It is part of the set, requiring level 70 [[Strength]], [[Ranged]], and [[Magic]] to be worn."),
			{"STRENGTH": 70, "RANGED": 70, "MAGIC": 70})

	def test_skill_level_of(self):
		self.assertEqual(wikireqs.extract("The flail requires an [[Attack]] level of 40 to wield."), {"ATTACK": 40})

	def test_scp_template(self):
		self.assertEqual(wikireqs.extract("Wearing it requires {{SCP|Defence|45}}."), {"DEFENCE": 45})

	def test_tool_level_to_use_is_skipped(self):
		self.assertEqual(wikireqs.extract("It requires 65 [[Attack]] to wield and 61 [[Woodcutting]] to use."),
			{"ATTACK": 65})

	def test_effect_threshold_is_skipped(self):
		self.assertEqual(wikireqs.extract("Players can chop starting at level 58 Woodcutting, though wielding "
			"needs the 65 [[Attack]]."), {"ATTACK": 65})

	def test_bonus_mentions_are_not_levels(self):
		self.assertEqual(wikireqs.extract("Same as the top, but with a +3 [[prayer bonus]] when worn."), {})

	def test_making_sentences_are_skipped(self):
		self.assertEqual(wikireqs.extract("It can be made at 66 [[Crafting]] and is worn in the weapon slot."), {})

	def test_other_item_sentence_is_skipped(self):
		self.assertEqual(wikireqs.extract("75 [[Attack]] is required to wield the [[Arclight]].", "Darklight"), {})

	def test_combat_level(self):
		self.assertEqual(wikireqs.extract("It requires 20 [[Strength]], 10 [[Defence]], and 40 [[Combat]] to equip."),
			{"STRENGTH": 20, "DEFENCE": 10, "COMBAT": 40})

	def test_quests(self):
		quests = {"Dragon Slayer I", "Recipe for Disaster", "Shadow of the Storm"}
		found, skipped = wikireqs.extract_quests(
			"It requires 40 [[Defence]] and completion of the [[Dragon Slayer I]] quest to equip.", "Rune platebody", quests)
		self.assertEqual((found, skipped), (["Dragon Slayer I"], []))
		found, skipped = wikireqs.extract_quests(
			"To wield it the player must have completed the [[Recipe for Disaster]] subquests.", "Frying pan", quests)
		self.assertEqual(found, [])
		self.assertEqual(len(skipped), 1)
		found, _ = wikireqs.extract_quests("Upon completing [[Shadow of the Storm]], the equipped sword changes.",
			"Silverlight", quests)
		self.assertEqual(found, [])

	def test_quest_id(self):
		self.assertEqual(wikireqs.quest_id("Heroes' Quest"), "HEROES_QUEST")
		self.assertEqual(wikireqs.quest_id("Wanted!"), "WANTED")


class VariantsTest(unittest.TestCase):
	def test_canonical_chain(self):
		self.assertEqual(equipment.canonical_map({3: 2, 2: 1}), {3: 1, 2: 1})

	def test_canonical_cycle_raises(self):
		with self.assertRaises(ValueError):
			equipment.canonical_map({1: 2, 2: 1})

	def test_cache_variants_by_name_and_stats(self):
		calc = {10: calc_record(10, "Whip", stats=82), 20: calc_record(20, "Whip", "Other", stats=90)}
		cache_items = {
			10: {"name": "Whip", "wearPos1": 3, "params": {"1": 82, "10": 82}},
			20: {"name": "Whip", "wearPos1": 3, "params": {"1": 90, "10": 90}},
			11: {"name": "Whip", "wearPos1": 3, "params": {"1": 82, "10": 82}},       # same stats as 10
			12: {"name": "Whip", "wearPos1": 3, "params": {"1": 1}},                 # matches none
			13: {"name": "Whip", "wearPos1": -1, "params": {"1": 82, "10": 82}},     # not equippable
			14: {"name": "Whip", "wearPos1": 3, "noted": True, "params": {}},
		}
		variants, ambiguous = equipment.cache_variants(cache_items, calc, {})
		self.assertEqual(variants, {11: 10})
		self.assertEqual(ambiguous, [(12, "Whip", 0)])


class ResolveTest(unittest.TestCase):
	def setUp(self):
		self.calc = [calc_record(1, "Rune platebody"), calc_record(2, "Rune platebody (g)"),
			calc_record(3, "Ahrim's hood"), calc_record(4, "Ahrim's hood", "50"), calc_record(5, "Air battlestaff")]
		self.items = {r["id"]: {"id": r["id"], "name": r["name"], "version": r["version"],
			"canonicalId": 1 if r["id"] == 2 else r["id"]} for r in self.calc}

	def resolve(self, cache, wiki, quests=None, overrides=()):
		diag = equipment.Diagnostics()
		equipment.resolve_requirements(self.items, {r["id"]: r for r in self.calc}, cache, wiki, quests or {},
			list(overrides), diag)
		return diag

	def test_same_name_inheritance_and_canonical_fallback(self):
		cache = {1: {"DEFENCE": 40}, 2: {}, 3: {"MAGIC": 70, "DEFENCE": 70}, 4: {}, 5: {}}
		self.resolve(cache, {}, quests={"Rune platebody": ["Dragon Slayer I"]})
		self.assertEqual(self.items[4]["requirements"], [skill("DEFENCE", 70), skill("MAGIC", 70)])
		self.assertEqual(self.items[2]["requirementsSource"], "inherited:1")
		self.assertEqual(self.items[2]["requirements"][1]["quest"], "Dragon Slayer I")

	def test_conflict_keeps_candidates_and_replace_override_settles(self):
		cache = {1: {}, 2: {}, 3: {}, 4: {}, 5: {"CRAFTING": 66}}
		wiki = {"Air battlestaff": {"ATTACK": 30, "MAGIC": 30}}
		diag = self.resolve(cache, wiki)
		self.assertEqual(self.items[5]["requirements"], "unknown")
		self.assertEqual(self.items[5]["requirementCandidates"]["cache"], [skill("CRAFTING", 66)])
		self.assertEqual(len(diag.conflicts), 1)
		override = {"items": [{"name": "Air battlestaff"}], "mode": "replace",
			"requirements": [skill("ATTACK", 30), skill("MAGIC", 30)], "reason": "r", "source": "s"}
		self.resolve(cache, wiki, overrides=[override])
		self.assertEqual(self.items[5]["requirementsSource"], "override")
		self.assertEqual(self.items[5]["requirements"], [skill("ATTACK", 30), skill("MAGIC", 30)])

	def test_add_override_onto_unknown_is_reported(self):
		cache = {1: {}, 2: {}, 3: {}, 4: {}, 5: {"CRAFTING": 66}}
		override = {"items": [{"name": "Air battlestaff"}], "mode": "add", "requirements": [skill("SLAYER", 1)],
			"reason": "r", "source": "s"}
		diag = self.resolve(cache, {"Air battlestaff": {"ATTACK": 30}}, overrides=[override])
		self.assertEqual(diag.add_onto_unknown, [(5, "Air battlestaff")])

	def test_override_needs_source(self):
		with self.assertRaises(ValueError):
			self.resolve({i: {} for i in self.items}, {}, overrides=[
				{"items": [{"name": "Air battlestaff"}], "mode": "add", "requirements": [], "reason": "r"}])


class SelectorTest(unittest.TestCase):
	records = [{"id": 1, "name": "Arclight", "version": "Charged"}, {"id": 2, "name": "Arclight", "version": "Inactive"},
		{"id": 3, "name": "Slayer helmet (i)", "version": ""}, {"id": 4, "name": "Black slayer helmet (i)", "version": ""}]

	def test_versions(self):
		self.assertEqual(selectors.resolve({"name": "Arclight", "versions": ["Charged"]}, self.records), [1])
		self.assertEqual(selectors.resolve({"name": "Arclight", "excludeVersions": ["Charged"]}, self.records), [2])

	def test_pattern_is_full_match(self):
		self.assertEqual(selectors.resolve({"namePattern": "(?:[A-Z][a-z]+ )?[Ss]layer helmet \\(i\\)"}, self.records),
			[3, 4])

	def test_no_match_raises(self):
		with self.assertRaises(selectors.SelectorError):
			selectors.resolve({"name": "Twisted bow"}, self.records)


class BuildTest(unittest.TestCase):
	def build(self, effects):
		calc = [calc_record(4151, "Abyssal whip", stats=82)]
		cache_items = {4151: {"name": "Abyssal whip", "wearPos1": 3, "params": {"434": 0, "436": 70, "1": 82, "10": 82}}}
		return equipment.build(calc, {}, cache_items, {"Abyssal whip": "It requires 70 [[Attack]] to wield."}, set(),
			{"overrides": []}, {"effects": effects}, {"WHIP": {}})

	def test_record_shape(self):
		items, variants, _ = self.build([])
		item = items[0]
		self.assertEqual(item["slot"], "WEAPON")
		self.assertEqual(item["weaponCategory"], "WHIP")
		self.assertEqual(item["requirements"], [skill("ATTACK", 70)])
		self.assertEqual(item["requirementsSource"], "cache+wiki")
		self.assertEqual(item["canonicalId"], 4151)
		self.assertEqual(variants, {})

	def test_effect_on_missing_item_fails(self):
		with self.assertRaises(selectors.SelectorError):
			self.build([{"effect": "TWISTED_BOW", "items": [{"name": "Twisted bow"}], "source": "s"}])

	def test_effect_without_source_fails(self):
		with self.assertRaises(ValueError):
			self.build([{"effect": "X", "items": [{"name": "Abyssal whip"}]}])

	def test_category_key(self):
		self.assertEqual(equipment.category_key("Stab Sword"), "STAB_SWORD")
		self.assertEqual(equipment.category_key("blunt"), "BLUNT")
		self.assertEqual(equipment.category_key("2h Sword"), "2H_SWORD")
		self.assertIsNone(equipment.category_key(""))


if __name__ == "__main__":
	unittest.main()


class AliasStatsTest(unittest.TestCase):
	def test_alias_with_different_stats_keeps_its_own_canonical_but_inherits_requirements(self):
		# Ahrim's hood (0) is a calc alias of the undamaged hood but has no stats: owning it must not count
		# as owning working gear.
		calc = [calc_record(4708, "Ahrim's hood", "Undamaged", stats=5), calc_record(4860, "Ahrim's hood", "0"),
			calc_record(4856, "Ahrim's hood", "100", stats=5)]
		cache_items = {4708: {"name": "Ahrim's hood", "wearPos1": 0, "params": {"434": 1, "436": 70}},
			4860: {"name": "Ahrim's hood", "wearPos1": 0, "params": {}},
			4856: {"name": "Ahrim's hood", "wearPos1": 0, "params": {}}}
		items, variants, diag = equipment.build(calc, {"4860": 4708, "4856": 4708}, cache_items,
			{"Ahrim's hood": ""}, set(), {"overrides": []}, {"effects": []}, {"WHIP": {}})
		by_id = {i["id"]: i for i in items}
		self.assertEqual(by_id[4860]["canonicalId"], 4860)
		self.assertEqual(by_id[4856]["canonicalId"], 4708)
		self.assertEqual(by_id[4860]["requirements"], [skill("DEFENCE", 70)])
		self.assertEqual(variants, {"4856": 4708})
		self.assertEqual([d[0] for d in diag.alias_stat_differences], [4860])
