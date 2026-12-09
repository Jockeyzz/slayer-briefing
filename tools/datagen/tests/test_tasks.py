import unittest

from datagen import crosscheck, monsters, tasks


def row(row_id, table, values):
	return {"id": row_id, "table": table, "values": values}


def pad(values, width):
	return values + [None] * (width - len(values))


def small_cache():
	"""A hand-built slice shaped like the real cache extract (values copied from rev243 rows)."""
	rows = [
		# SlayerTask 113: Abyssal Demons, id 42, combat 85, Slayer 85, extension via unlock 6405.
		row(6255, 113, pad([[42], [85], [85, 18], None, None, None, None, None, [23], ["abyssal demons"],
			["Abyssal Demons"], None, None, None, None, [6405, 200, 250]], 20)),
		# Aviansies: any-of Strength 60 / Agility 60.
		row(6306, 113, pad([[94], None, None, [60, 2, 60, 16], None, None, None, None, [3], ["aviansies"],
			["Aviansies"]], 20)),
		row(6311, 113, pad([[98], None, None, None, None, None, None, None, [23], ["boss"], ["Boss"]], 20)),
		row(6191, 113, pad([[-1], None, [91, 18], None, None, None, None, None, [3], ["Cerberus"], ["Cerberus"]], 20)),
		row(6331, 113, pad([[-1], [100], None, None, None, None, None, None, [20], [""], [""]], 20)),
		# SlayerMasterTask 114.
		row(6523, 114, [[5], [6255], [12], [130], [200], None, None, None, None]),
		row(6600, 114, [[8], [6255], [9], [120], [170], [6341], None, None, None]),
		row(6601, 114, [[5], [6306], [8], [120], [200], None, [6410], None, None]),
		row(6602, 114, [[5], [6311], [12], [-1], [-1], None, [6412], None, None]),
		row(6603, 114, [[10], [6255], [8], [120], [180], None, None, [1, 10, 25, 2, 50, 100], None]),
		row(6604, 114, [[11], [6255], [1], [1], [2], None, None, None, None]),
		# SlayerArea 115, SlayerTaskSublist 116, SlayerUnlock 117, SlayerModifiers 131.
		row(6341, 115, pad([[1], None, ["in the Catacombs of Kourend"], ["Catacombs of Kourend"]], 9)),
		row(6190, 116, [[1], [20], None, None, [6191]]),
		row(6405, 117, pad([[13], [100], None, ["Augment My Abbies"]], 8)),
		row(6410, 117, pad([[17], [80], None, ["Watch the Birdie"]], 8)),
		row(6412, 117, pad([[19], [200], None, ["Like a Boss"]], 8)),
		row(7203, 131, [[1], ["Slayer Points Increase"], None, None, None]),
		row(7204, 131, [[2], ["Slayer Quantity Change"], None, None, None]),
	]
	names = {6523: "duradel_abyssaldemons", 6600: "konar_abyssaldemons", 6601: "duradel_aviansies",
		6602: "duradel_boss", 6603: "mortimer_abyssaldemons", 6604: "leagues_cows",
		6255: "slayer_target_abyssaldemons", 6405: "slayer_rewards_longer_abyssaldemons",
		6410: "slayer_rewards_unlock_aviansies", 6412: "slayer_rewards_unlock_bosses"}
	return {"rows": {str(r["id"]): r for r in rows}, "rowNames": {str(k): v for k, v in names.items()},
		"npcs": {"415": {"name": "Abyssal demon", "task": 42}, "7241": {"name": "Abyssal demon", "task": 42},
			"9999": {"name": "Gorak", "task": 82}}}


class TaskBuildTest(unittest.TestCase):
	def setUp(self):
		self.cache = small_cache()
		self.tasks, self.masters = tasks.build_tasks(self.cache)

	def test_master_ids_come_from_row_names_and_skip_leagues(self):
		self.assertEqual(self.masters[5][:2], ("DURADEL", "Duradel"))
		self.assertEqual(self.masters[10][:2], ("MORTIMER", "Mortimer"))
		self.assertNotIn(11, self.masters)

	def test_inconsistent_master_prefix_is_an_error(self):
		self.cache["rowNames"]["6600"] = "duradel_abyssaldemons"  # id 8 would be both konar and duradel
		self.cache["rowNames"]["6523"] = "konar_abyssaldemons"
		with self.assertRaises(ValueError):
			tasks.master_ids(self.cache)

	def test_regular_task(self):
		t = self.tasks[(42, None)]
		self.assertEqual((t["name"], t["slayerLevel"], t["combatLevel"], t["isBoss"]), ("Abyssal Demons", 85, 85, False))
		self.assertEqual(t["extension"]["min"], 200)
		self.assertEqual(t["extension"]["unlock"]["name"], "Augment My Abbies")
		self.assertEqual([m["master"] for m in t["masters"]], ["DURADEL", "KONAR", "MORTIMER"])
		konar = [m for m in t["masters"] if m["master"] == "KONAR"][0]
		self.assertEqual(konar["konarAreaIds"], [1])
		mortimer = [m for m in t["masters"] if m["master"] == "MORTIMER"][0]
		self.assertEqual(mortimer["modifiers"][1], {"modifier": "Slayer Quantity Change", "min": 50, "max": 100})

	def test_any_of_requirement_and_unlock(self):
		t = self.tasks[(94, None)]
		self.assertEqual(t["slayerLevel"], 1)
		self.assertEqual(t["otherRequirements"][0]["type"], "anyOf")
		self.assertEqual([r["skill"] for r in t["otherRequirements"][0]["of"]], ["STRENGTH", "AGILITY"])
		self.assertEqual(t["masters"][0]["unlock"]["name"], "Watch the Birdie")

	def test_boss_tasks(self):
		generic = self.tasks[(98, None)]
		self.assertEqual(generic["masters"][0]["min"], None)
		cerberus = self.tasks[(98, 20)]
		self.assertTrue(cerberus["isBoss"])
		self.assertEqual((cerberus["name"], cerberus["slayerLevel"]), ("Cerberus", 91))

	def test_unnamed_stub_rows_are_skipped(self):
		self.assertNotIn("", [t["name"] for t in self.tasks.values()])
		self.assertEqual(len(self.tasks), 4)


class MonsterJoinTest(unittest.TestCase):
	def calc(self, npc_id, name, version=""):
		return {"id": npc_id, "name": name, "version": version, "level": 124, "size": 1, "speed": 4,
			"style": ["Stab"], "max_hit": "8", "attributes": ["demon"], "weakness": None, "immunities": {"burn": None},
			"skills": {"atk": 97, "def": 135, "hp": 150, "magic": 1, "ranged": 1, "str": 67},
			"offensive": {"atk": 0, "magic": 0, "magic_str": 0, "ranged": 0, "ranged_str": 0, "str": 0},
			"defensive": {"flat_armour": 0, "crush": 20, "magic": 0, "heavy": 20, "standard": 20, "light": 20,
				"slash": 20, "stab": 20}}

	def test_join_filter_and_memberships(self):
		cache = small_cache()
		task_map, _ = tasks.build_tasks(cache)
		wiki = [
			{"page_name": "Abyssal demon", "version_anchor": "Standard", "id": ["415", "416"], "poisonous": "No",
				"slayer_category": ["Abyssal Demons"], "cannon_immune": "Not immune", "slayer_level": 85},
			{"page_name": "Cow", "id": ["81"], "slayer_category": ["Cows"]},
			{"page_name": "Aviansie", "id": ["3169"], "slayer_category": ["Aviansie", "Bosses"]},
			{"page_name": "Cerberus", "id": ["5862"], "slayer_category": ["Hellhounds", "Bosses"]},
		]
		overrides = {"extraMonsters": [{"taskId": 98, "bossSublistId": 20, "pages": ["Cerberus"]}]}
		calc = [self.calc(415, "Abyssal demon", "Standard"), self.calc(81, "Cow"), self.calc(3169, "Aviansie"),
			self.calc(5862, "Cerberus"), self.calc(1, "Man")]
		records, members, diag = monsters.build_monsters(calc, wiki, cache, task_map, overrides)
		self.assertEqual(sorted(records), ["abyssal-demon#standard", "aviansie", "cerberus"])
		demon = records["abyssal-demon#standard"]
		self.assertEqual(demon["npcIds"], [415, 416])
		self.assertEqual((demon["poison"], demon["cannonImmune"], demon["taskIds"]), ("NONE", "no", [42]))
		self.assertEqual(records["aviansie"]["taskIds"], [94])
		self.assertEqual(members["cerberus"], {(98, 20)})
		self.assertEqual(diag.unmatched_categories["Cows"], 1)  # "Cows" is not a task in the small cache
		self.assertEqual(diag.unmatched_categories["Hellhounds"], 1)
		self.assertEqual(diag.param_unknown_task[82], 1)
		self.assertEqual(diag.wiki_only_memberships, [("aviansie", 94)])

	def test_excluded_memberships_drop_the_monster_and_must_exist(self):
		cache = small_cache()
		task_map, _ = tasks.build_tasks(cache)
		wiki = [{"page_name": "Aviansie", "id": ["3169"], "slayer_category": ["Aviansie"]}]
		calc = [self.calc(3169, "Aviansie")]
		drop = {"extraMonsters": [], "excludedMonsters": [{"taskId": 94, "monsterKeys": ["aviansie"]}]}
		records, members, _ = monsters.build_monsters(calc, wiki, cache, task_map, drop)
		self.assertNotIn("aviansie", records, "its only task was excluded, so it is not bundled")
		stale = {"extraMonsters": [], "excludedMonsters": [{"taskId": 42, "monsterKeys": ["aviansie"]}]}
		with self.assertRaises(ValueError):
			monsters.build_monsters(calc, wiki, cache, task_map, stale)


class CrossCheckParseTest(unittest.TestCase):
	def test_parse_rows(self):
		wikitext = (
			"{| class=\"wikitable\"\n!Monster\n|-\n|[[Slayer task/Abyssal demons|Abyssal Demons]]\n|130-200\n"
			"|200-250\n|data-sort-value=\"8585\"|{{SCP|Slayer|85}}\n|[[Abyssal Sire]]\n|{{+=|weight|12|echo=2}}\n"
			"|-\n|[[Ankou]]\n|\n*[[Stronghold of Security]]\n|data-sort-value=\"50\"|50\n|91-150\n"
			"|{{+=|weight|5|echo=2}}\n|-\n|[[Slayer task/boss|Bosses]]\n|3-35\n|{{+=|weight|8|echo=2}}\n"
			"|-\n|[[Cockatrice]]\n|40-90\n|8\n|}")
		self.assertEqual(list(crosscheck.parse_assignments(wikitext)), [
			("Abyssal Demons", (130, 200), 12), ("Ankou", (50, 50), 5), ("Boss", (3, 35), 8)])


if __name__ == "__main__":
	unittest.main()
