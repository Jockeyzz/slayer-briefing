import json
import os
import unittest

from datagen import taskinfo

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
WIKI = "https://oldschool.runescape.wiki/w/Slayer_task"

CACHE_ITEMS = {
	"1": {"name": "Earmuffs", "noted": False, "placeholder": False},
	"2": {"name": "Earmuffs", "noted": True, "placeholder": False},
	"3": {"name": "Bag of salt", "noted": False, "placeholder": False},
	"4": {"name": "Black slayer helmet", "noted": False, "placeholder": False},
	"5": {"name": "Slayer helmet (i)", "noted": False, "placeholder": False},
}
CACHE = {"rows": {"6393": {"table": 117, "values": [[1], [10], [4136], ["Slug Salter"]]}},
	"rowNames": {"6393": "slayer_rewards_autokill_rockslugs"}}
TASKS = [
	{"id": 38, "bossSublistId": None, "name": "Banshees", "masters": [{}], "monsterKeys": ["banshee"]},
	{"id": 51, "bossSublistId": None, "name": "Rockslugs", "masters": [{}], "monsterKeys": ["rockslug"]},
	{"id": 98, "bossSublistId": None, "name": "Boss", "masters": [{}], "monsterKeys": []},
	{"id": 58, "bossSublistId": None, "name": "Old", "masters": [], "monsterKeys": ["x"]},
]


def supplies():
	out = []
	for sid in taskinfo.SUPPLY_IDS:
		out.append({"id": sid, "label": sid, "reason": "r", "items": [{"name": "Bag of salt"}], "requirements": [],
			"source": WIKI})
	return out


def doc(tasks):
	return {"schemaVersion": 1, "supplies": supplies(), "tasks": tasks}


def banshees(**item):
	entry = {"id": "earmuffs", "role": "PROTECTION", "label": "Earmuffs", "reason": "screams",
		"worn": [{"name": "Earmuffs"}], "carried": [], "source": WIKI}
	entry.update(item)
	return {"taskId": 38, "bossSublistId": None, "name": "Banshees", "source": WIKI, "items": [entry], "notes": []}


def rockslugs():
	return {"taskId": 51, "bossSublistId": None, "name": "Rockslugs", "source": WIKI, "notes": [],
		"items": [{"id": "salt", "role": "FINISHING", "label": "Bag of salt", "reason": "finish",
			"worn": [], "carried": [{"name": "Bag of salt"}], "autoUnlock": "slayer_rewards_autokill_rockslugs",
			"source": WIKI}]}


def lint(d):
	return taskinfo.lint(d, TASKS, {"banshee", "rockslug", "x"}, CACHE_ITEMS, {1, 4, 5}, CACHE, lambda w, r: [])


class ResolveTest(unittest.TestCase):
	def test_name_skips_noted_ids(self):
		self.assertEqual(taskinfo.resolve({"name": "Earmuffs"}, CACHE_ITEMS), [1])

	def test_pattern(self):
		self.assertEqual(taskinfo.resolve({"namePattern": r"(?i)(\w+ )?slayer helmet( \(i\))?"}, CACHE_ITEMS), [4, 5])

	def test_no_match_is_an_error(self):
		with self.assertRaises(taskinfo.TaskInfoError):
			taskinfo.resolve({"name": "Nose peg"}, CACHE_ITEMS)


class LintTest(unittest.TestCase):
	def test_valid_document(self):
		self.assertEqual(lint(doc([banshees(), rockslugs()])), [])

	def test_every_holdable_task_needs_an_entry(self):
		errors = lint(doc([banshees()]))
		self.assertTrue(any("task 51/None" in e and "no task-info entry" in e for e in errors), errors)
		# Neither the generic boss task nor a task no master assigns is required.
		self.assertFalse(any("task 98/None" in e or "task 58/None" in e for e in errors), errors)

	def test_worn_items_must_be_equipment(self):
		errors = lint(doc([banshees(worn=[{"name": "Bag of salt"}]), rockslugs()]))
		self.assertTrue(any("no equipment record" in e for e in errors), errors)

	def test_bad_selector_role_source_and_monster(self):
		errors = lint(doc([banshees(worn=[{"name": "Nose peg"}], role="MAYBE", source="http://example.com",
			monsterKeys=["cow"]), rockslugs()]))
		for text in ("matches no cache item", "role must be", "wiki URL", "not a monster of the task"):
			self.assertTrue(any(text in e for e in errors), (text, errors))

	def test_unknown_unlock_and_missing_supply(self):
		d = doc([banshees(autoUnlock="slayer_rewards_nothing"), rockslugs()])
		d["supplies"] = d["supplies"][1:]
		errors = lint(d)
		self.assertTrue(any("no SlayerUnlock row" in e for e in errors), errors)
		self.assertTrue(any("missing antipoison" in e for e in errors), errors)


class BuildTest(unittest.TestCase):
	def test_ids_and_unlocks_resolve(self):
		out = taskinfo.build(doc([banshees(worn=[{"name": "Earmuffs"}, {"name": "Bag of salt"}]), rockslugs()]),
			CACHE_ITEMS, CACHE, {1, 4, 5})
		ear = out["tasks"][0]["items"][0]
		self.assertEqual(ear["wornItemIds"], [1])  # the non-equipment id is dropped from worn options
		salt = out["tasks"][1]["items"][0]
		self.assertEqual(salt["carriedItemIds"], [3])
		self.assertEqual(salt["autoUnlock"], {"type": "slayerUnlock", "unlockRow": 6393, "name": "Slug Salter",
			"gameval": "slayer_rewards_autokill_rockslugs"})


class CommittedFileTest(unittest.TestCase):
	def test_curated_file_shape(self):
		with open(os.path.join(ROOT, "data", "curated", "task-info.json"), encoding="utf-8") as f:
			d = json.load(f)
		self.assertEqual(d["schemaVersion"], 1)
		self.assertEqual(sorted(s["id"] for s in d["supplies"]), sorted(taskinfo.SUPPLY_IDS))
		self.assertGreaterEqual(len(d["tasks"]), 149)


if __name__ == "__main__":
	unittest.main()
