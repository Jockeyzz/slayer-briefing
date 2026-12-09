"""Location table parsing, the travel estimate rule and the curated-file lint (no network)."""

import copy
import io
import json
import os
import unittest
import zipfile

import locations_lint
from datagen import collision, locations, wikitable

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
CURATED = os.path.join(ROOT, "data", "curated")

PAGE = """Intro.
==Location comparison==
{| class="wikitable"
!Location
!Maplink
!width="120px"|Amount
!Multicombat
!Cannonable
!Safespottable
!Notes
|-
|[[Slayer Tower]] ({{FloorNumber|uk=2}})
|{{Map|type=maplink
|location = [[Slayer Tower]] ({{FloorNumber|uk=2}})
|plane = 2
|3408,3573|3411,3564
|mtype = pin
}}
|14
|{{No}}
|{{Yes}}
|{{Yes}}<br>
|Notes with a [[link|label]].
|-
|[[Catacombs of Kourend]]
|{{Map|mapID=-1|mtype=pin|x:1708,y:10014|x:1709,y:10018,icon:redPin}}
|{{nowrap|18 [[Mutated Bloodveld]]s}}
|{{Yes}}
|Partly
|{{No}}
|
|}
==Safespots==
"""


class WikiTableTest(unittest.TestCase):
	def test_parses_rows_pins_planes_and_flags(self):
		rows = wikitable.parse(PAGE)
		self.assertEqual(2, len(rows))
		tower, catacombs = rows
		self.assertEqual("[[Slayer Tower]] ({{FloorNumber|uk=2}})", tower["label"])
		self.assertEqual(2, tower["plane"])
		self.assertEqual([(3408, 3573), (3411, 3564)], tower["pins"])
		self.assertEqual((14, "no", "yes", "yes"),
			(tower["amount"], tower["multiCombat"], tower["cannon"], tower["safespot"]))
		self.assertEqual([(1708, 10014), (1709, 10018)], catacombs["pins"])
		self.assertEqual(18, catacombs["amount"])
		self.assertEqual("unknown", catacombs["cannon"], "anything but {{Yes}}/{{No}} stays unknown")

	def test_colon_pins_and_map_centre(self):
		plane, pins = wikitable.map_pins("{{Map|type=maplink|1480:3719,levels:53,icon:bluePin|1444:3704,levels:62}}")
		self.assertEqual([(1480, 3719), (1444, 3704)], pins)
		_, pins = wikitable.map_pins("{{Map|x=1219|y=3490|mtype=pin|1237,3518,title:Troll|1241,3513}}")
		self.assertEqual([(1237, 3518), (1241, 3513)], pins, "x=/y= is the map centre when the map has pins")
		_, pins = wikitable.map_pins("{{Map|name=Cave|x=2856|y=3168|r=4|mtype=square}}")
		self.assertEqual([(2856, 3168)], pins, "x=/y= alone is the marked point")

	def test_points_keep_each_templates_plane(self):
		# One template per floor, plane given after the pins on the second (Slayer task/Monkeys, Marim).
		cell = "{{Map|mtype=pin|2752,2782,title:Monkey Archer}} {{Map|mtype=pin|2768,2794,title:x|plane=1}}"
		self.assertEqual([(2752, 2782, 0), (2768, 2794, 1)], wikitable.map_points(cell))
		self.assertEqual((1, [(2752, 2782), (2768, 2794)]), wikitable.map_pins(cell), "estimate input unchanged")
		tower = wikitable.parse(PAGE)[0]
		self.assertEqual([(3408, 3573, 2), (3411, 3564, 2)], tower["points"])

	def test_missing_section_is_an_error(self):
		with self.assertRaises(wikitable.TableError):
			wikitable.parse("==Drops==\nnothing")


METHOD = {"id": "m", "kind": "ITEM", "arrival": {"x": 100, "y": 100, "plane": 0}}
PLACES = {"door": {"id": "door", "x": 110, "y": 104, "plane": 0},
	"nowhere": {"id": "nowhere", "x": None, "y": None, "plane": None}}


class EstimateTest(unittest.TestCase):
	def test_walk_is_chebyshev_tiles_at_running_speed_plus_transitions(self):
		est = locations.estimate({"path": ["door"], "then": "walk", "transitions": 1}, METHOD, PLACES,
			[(130, 104), (111, 120)])
		# 10 tiles to the door, then 16 to the nearest pin (111, 120); 26 tiles / 2 per tick * 0.6 s + 1.2 s.
		self.assertEqual({"walkTiles": 26, "walkSeconds": 9.0, "transitions": 1, "walkComplete": True,
			"surfaceComplete": True}, est)

	def test_dungeon_interior_and_missing_coordinates_make_it_incomplete(self):
		inside = locations.estimate({"path": ["door"], "then": "enter", "transitions": 1}, METHOD, PLACES, [])
		self.assertEqual((10, 4.2, False, True), (inside["walkTiles"], inside["walkSeconds"], inside["walkComplete"],
			inside["surfaceComplete"]))
		unknown = locations.estimate({"path": ["nowhere"], "then": "enter", "transitions": 1}, METHOD, PLACES, [])
		self.assertFalse(unknown["walkComplete"])
		self.assertFalse(unknown["surfaceComplete"], "the walk to the entrance is unknown")
		self.assertEqual(0, unknown["walkTiles"])

	def test_enter_at_walks_inside_from_a_mapped_point_without_counting_the_jump(self):
		places = dict(PLACES, inside={"id": "inside", "x": 110, "y": 9900, "plane": 0})
		est = locations.estimate({"path": ["door"], "enterAt": "inside", "then": "walk", "transitions": 1}, METHOD,
			places, [(120, 9905)])
		# 10 tiles to the door; the dungeon entrance is a transition, not 9796 tiles; then 10 tiles inside.
		self.assertEqual({"walkTiles": 20, "walkSeconds": 7.2, "transitions": 1, "walkComplete": True,
			"surfaceComplete": True}, est)

	def test_map_points_are_pins_else_mapped_entrances_else_none(self):
		places = dict(PLACES, door=dict(PLACES["door"], source="https://oldschool.runescape.wiki/w/Door"))
		row = {"points": [(5, 6, 1)], "pins": [(5, 6)], "plane": 1}
		self.assertEqual(([{"x": 5, "y": 6, "plane": 1}], "monsters", "src", None),
			locations.map_points(row, [], places, "src", OPEN))
		table = {"pins": [[7, 8], [7, 8]], "plane": 2}
		self.assertEqual(([{"x": 7, "y": 8, "plane": 2}], "monsters", "src", None),
			locations.map_points(table, [], places, "src", OPEN), "curated tables: one plane, duplicates dropped")
		routes = [{"path": ["door"]}, {"path": ["door", "nowhere"]}, {"path": []}]
		self.assertEqual(([{"x": 110, "y": 104, "plane": 0}], "entrance", "https://oldschool.runescape.wiki/w/Door",
			None), locations.map_points({"pins": [], "plane": 0}, routes, places, "src", OPEN),
			"the last mapped place of each path; an unmapped one is skipped, never guessed")
		self.assertEqual(([], None, None, None), locations.map_points({"pins": [], "plane": 0},
			[{"path": ["nowhere"]}], places, "src", OPEN))

	def test_pins_nobody_can_stand_on_fall_back_to_walkable_entrances(self):
		# Shortest Path said "Destination could not be reached" for pins off the game map.
		places = dict(PLACES, door=dict(PLACES["door"], source="https://oldschool.runescape.wiki/w/Door"))
		walls = Walkable({(110, 104, 0)})
		row = {"points": [(5, 6, 0)], "pins": [(5, 6)], "plane": 0}
		points, origin, _, check = locations.map_points(row, [{"path": ["door"]}], places, "src", walls)
		self.assertEqual(([{"x": 110, "y": 104, "plane": 0}], "entrance"), (points, origin))
		self.assertIn("all 1 pins dropped", check)
		self.assertIn(collision.SOURCE, check)
		self.assertEqual(([], None, None), locations.map_points(row, [{"path": ["door"]}], places, "src",
			Walkable(set()))[:3], "an entrance nobody can stand on is not a target either")


class Walkable:
	"""A path map with exactly the given walkable tiles (no tolerance); all of them reached unless ``reached``."""

	def __init__(self, tiles, reached=None):
		self.tiles = tiles
		self.reached = tiles if reached is None else reached

	def walkable(self, x, y, plane):
		return (x, y, plane) in self.tiles

	def reaches(self, x, y, plane):
		return (x, y, plane) in self.reached


class _Open:
	def walkable(self, x, y, plane):
		return True

	def reaches(self, x, y, plane):
		return True


OPEN = _Open()


class CollisionTest(unittest.TestCase):
	@staticmethod
	def region_zip(open_tiles):
		"""One region (0_0) in Shortest Path's layout, with the north edge of each (x, y, plane) open."""
		bits = bytearray(collision.REGION_SIZE * collision.REGION_SIZE * collision.FLAG_COUNT * 4 // 8)
		for x, y, plane in open_tiles:
			bit = ((plane * 64 + y) * 64 + x) * 4 + collision.FLAG_NORTH
			bits[bit >> 3] |= 1 << (bit & 7)
		buf = io.BytesIO()
		with zipfile.ZipFile(buf, "w") as z:
			z.writestr("0_0", bytes(bits))
		return buf.getvalue()

	def test_reads_shortest_paths_layout(self):
		cmap = collision.CollisionMap.from_zip(self.region_zip([(10, 20, 3)]))
		self.assertTrue(cmap.walkable(10, 20, 3))
		self.assertTrue(cmap.walkable(10, 21, 3), "the tile north of an open north edge can move south")
		self.assertFalse(cmap.walkable(10, 20, 0))
		self.assertFalse(cmap.walkable(30, 30, 3))
		self.assertFalse(cmap.walkable(500, 500, 0), "no region: nothing walkable")
		self.assertTrue(cmap.near_walkable(12, 18, 3), "within Shortest Path's default 2 tiles")
		self.assertFalse(cmap.near_walkable(13, 20, 3))

	def test_transport_tables_and_reachability(self):
		tables = ["# Origin\tDestination\tmenuOption\n1 1 0\t40 40 1\tClimb\n\t50 50 0\tAnywhere\n",
			"#Destination\tItems\n# a comment\n60 60 0\t\n"]
		edges, teleports = collision.parse_transports(tables)
		self.assertEqual({(1, 1, 0): [(40, 40, 1)]}, edges)
		self.assertEqual([(50, 50, 0), (60, 60, 0)], teleports, "origin-less rows and destination tables teleport")
		# North edges open from (0,0) to (0,3) on plane 0; a transport at (0,2) leads to (40,40,1).
		cmap = collision.CollisionMap.from_zip(self.region_zip([(0, y, 0) for y in range(3)]
			+ [(40, 40, 1), (30, 30, 0)]))
		paths = collision.PathMap(cmap, {(0, 2, 0): [(40, 40, 1)]}, [], start=(0, 0, 0))
		self.assertTrue(paths.reaches(0, 3, 0))
		self.assertTrue(paths.reaches(40, 41, 1), "through the transport, then walking")
		self.assertFalse(paths.reaches(30, 31, 0), "walkable, but nothing leads there (a closed-off pocket)")

	def test_check_points_keeps_walkable_pins_and_fixes_a_wrong_floor(self):
		cmap = Walkable({(1, 1, 0), (5, 5, 3), (6, 6, 3), (7, 7, 2)})
		pins = [{"x": 1, "y": 1, "plane": 0}, {"x": 9, "y": 9, "plane": 0}]
		self.assertEqual(([pins[0]], "1 of 2 not walkable"), collision.check_points(pins, cmap))
		chance = pins + [{"x": 9, "y": 10 + n, "plane": 0} for n in range(3)]
		points, note = collision.check_points(chance, cmap)
		self.assertEqual([], points, "1 of 5 walkable: a set in another layout, kept by chance (Kalphite Cave)")
		self.assertEqual("all 5 pins dropped: 1 walkable on their plane, not a majority on any plane", note)
		cmap.tiles.add((8, 8, 3))
		tower = [{"x": x, "y": x, "plane": 0} for x in (5, 6, 8, 7)]
		points, note = collision.check_points(tower, cmap)
		self.assertEqual([{"x": 5, "y": 5, "plane": 3}, {"x": 6, "y": 6, "plane": 3}, {"x": 8, "y": 8, "plane": 3}],
			points)
		self.assertEqual("plane 0 -> 3 (3 of 4 pins walkable there)", note)
		self.assertEqual([], collision.check_points(tower[:2] + [tower[3], {"x": 9, "y": 9, "plane": 0}], cmap)[0],
			"2 of 4 on another plane is not enough to call the floor wrong (River Lum birds)")
		split = [{"x": 5, "y": 5, "plane": 0}, {"x": 7, "y": 7, "plane": 0}]
		self.assertEqual([], collision.check_points(split, cmap)[0], "no clear majority: no plane is guessed")
		self.assertEqual([], collision.check_points([{"x": 9, "y": 9, "plane": 0}], cmap)[0])

	def test_only_pins_shortest_path_reaches_are_kept(self):
		# God Wars aviansies: the set is real (all walkable on plane 2), part of it is a section Shortest Path has
		# no way into; Karuulm hydras: walkable, but Shortest Path knows no way into the dungeon at all.
		pins = [{"x": x, "y": 1, "plane": 2} for x in range(4)]
		walkable = {(x, 1, 2) for x in range(4)}
		points, note = collision.check_points(pins, Walkable(walkable, reached={(0, 1, 2), (1, 1, 2)}))
		self.assertEqual(pins[:2], points)
		self.assertEqual("2 of 4 out of Shortest Path's reach", note)
		self.assertEqual(([], "4 of 4 out of Shortest Path's reach"),
			collision.check_points(pins, Walkable(walkable, reached=set())))

	def test_curated_flags_fill_only_what_the_table_leaves_unknown(self):
		row = {"multiCombat": "unknown", "cannon": "no", "safespot": "unknown"}
		loc = {"flags": {"safespot": {"value": "yes", "source": "s", "quote": "q"}}}
		self.assertEqual({"multiCombat": "unknown", "cannon": "no", "safespot": "yes"}, locations.row_flags(row, loc))

	def test_fairy_rings_count_two_teleports(self):
		self.assertEqual(3.0, locations.cast_seconds({"kind": "SPELL"}))
		self.assertEqual(6.0, locations.cast_seconds({"kind": "TRANSPORT"}))
		self.assertEqual(0.0, locations.cast_seconds({"kind": "WALK"}), "walking from a town has no teleport")


def load(name):
	with open(os.path.join(CURATED, name), encoding="utf-8") as f:
		return json.load(f)


class LintTest(unittest.TestCase):
	TASKS = [{"id": 42, "bossSublistId": None, "monsterKeys": ["abyssal-demon#standard"],
		"masters": [{"master": "KONAR", "konarAreaIds": [9]}]}]
	MONSTERS = {"abyssal-demon#standard"}
	ITEMS = {"11866": {"name": "Slayer ring (8)"}, "563": {"name": "Law rune"}, "999": {"name": "Note", "noted": True}}
	TABLES = {"Slayer task/Abyssal demons": [{"label": "[[Slayer Tower]] (Basement)", "plane": 0, "pins": [(1, 1)],
		"amount": 14, "multiCombat": "no", "cannon": "no", "safespot": "yes"}]}

	def valid(self):
		travel = {"methods": [{"id": "slayer-ring-slayer-tower", "name": "Slayer ring", "kind": "ITEM",
			"destination": "Tower", "arrival": {"x": 1, "y": 1, "plane": 0},
			"requirements": [{"type": "item", "name": "Slayer ring", "itemIds": [11866], "quantity": 1}],
			"source": "https://oldschool.runescape.wiki/w/Slayer_ring"}]}
		places = {"places": [{"id": "tower", "name": "Tower", "x": 1, "y": 2, "plane": 0,
			"source": "https://oldschool.runescape.wiki/w/Slayer_ring"}]}
		task_file = {"taskId": 42, "page": "Slayer task/Abyssal demons", "locations": [{
			"id": "slayer-tower-basement", "row": "[[Slayer Tower]] (Basement)", "name": "Basement",
			"monsterKeys": ["abyssal-demon#standard"], "konarAreaId": 9, "taskOnly": True,
			"routes": [{"methodId": "slayer-ring-slayer-tower", "path": ["tower"], "then": "enter",
				"transitions": 1}], "routesSource": "https://oldschool.runescape.wiki/w/Slayer_Tower"}]}
		return travel, places, [("abyssal-demons.json", task_file)]

	def run_lint(self, travel, places, files):
		return locations_lint.lint(travel, places, files, self.TABLES, self.TASKS, self.MONSTERS, self.ITEMS)

	def test_valid_files_pass(self):
		self.assertEqual([], self.run_lint(*self.valid()))

	def broken(self, mutate):
		travel, places, files = copy.deepcopy(self.valid())
		mutate(travel, places, files[0][1])
		return " | ".join(self.run_lint(travel, places, files))

	def test_catches_each_kind_of_mistake(self):
		cases = [
			(lambda t, p, f: f["locations"][0]["routes"][0].update(methodId="nope"), "unknown method"),
			(lambda t, p, f: f["locations"][0].update(monsterKeys=["cow"]), "not a monster of task"),
			(lambda t, p, f: f["locations"][0].update(row="[[Elsewhere]]"), "is not in the table"),
			(lambda t, p, f: f["locations"][0].update(konarAreaId=1), "konarAreaId 1"),
			(lambda t, p, f: f["locations"][0].update(goodForBursting="yes", burstingNote="x"), "single-combat"),
			(lambda t, p, f: f["locations"][0].update(routesSource=None), "routesSource"),
			(lambda t, p, f: f["locations"][0]["routes"][0].update(path=["gone"]), "unknown place"),
			(lambda t, p, f: f["locations"][0]["routes"][0].update(then="walk", path=[]), "is not used"),
			(lambda t, p, f: f["locations"][0]["routes"][0].update(enterAt="gone"), "unknown enterAt place"),
			(lambda t, p, f: f["locations"][0]["routes"][0].update(enterAt="tower"), "enterAt needs then walk"),
			(lambda t, p, f: t["methods"][0].update(source="http://example.com"), "source must be a wiki URL"),
			(lambda t, p, f: t["methods"][0]["requirements"][0].update(itemIds=[999]), "noted/placeholder"),
			(lambda t, p, f: t["methods"][0]["requirements"].append({"type": "assumption", "assumption": "X"}),
				"unknown assumption"),
			(lambda t, p, f: t["methods"][0]["requirements"].append({"type": "runes", "runes": [
				{"itemId": 563, "name": "Law rune", "qty": 0}]}), "bad rune"),
			(lambda t, p, f: t["methods"].append(dict(t["methods"][0], id="spare")), "not used by any route"),
			(lambda t, p, f: f["locations"][0].update(flags={"safespot": {"value": "no",
				"source": "https://oldschool.runescape.wiki/w/X", "quote": "q"}}), "flags only fill unknown"),
			(lambda t, p, f: f["locations"][0].update(flags={"cannon": {"value": "yes"}}), "wiki source and a quote"),
			(lambda t, p, f: t["methods"][0].update(kind="WALK"), "named 'Walk from <place>'"),
			(lambda t, p, f: t["methods"][0].update(kind="WALK", name="Walk from Tower", arrival=None),
				"named 'Walk from <place>'"),
		]
		for mutate, expected in cases:
			with self.subTest(expected=expected):
				self.assertIn(expected, self.broken(mutate))

	def test_boss_sub_tasks_are_matched_by_sublist(self):
		boss = {"id": 98, "bossSublistId": 16, "monsterKeys": ["abyssal-demon#standard"], "masters": []}
		generic = {"id": 98, "bossSublistId": None, "monsterKeys": [], "masters": [{"master": "NIEVE"}]}
		travel, places, files = copy.deepcopy(self.valid())
		files[0][1].update(taskId=98, bossSublistId=16)
		del files[0][1]["locations"][0]["konarAreaId"]
		lint = lambda: locations_lint.lint(travel, places, files, self.TABLES, self.TASKS + [boss, generic],
			self.MONSTERS, self.ITEMS)
		self.assertEqual([], lint())
		files[0][1]["bossSublistId"] = 17
		self.assertIn("bossSublistId 17 is not a task", " | ".join(lint()))
		del files[0][1]["bossSublistId"]
		self.assertIn("generic boss task", " | ".join(lint()))

	def test_coverage_counts_assigned_tasks_and_boss_sub_tasks(self):
		self.assertTrue(locations.needs_location({"monsterKeys": ["a"], "masters": [{}], "bossSublistId": None}))
		self.assertTrue(locations.needs_location({"monsterKeys": ["a"], "masters": [], "bossSublistId": 3}))
		self.assertFalse(locations.needs_location({"monsterKeys": [], "masters": [{}], "bossSublistId": None}))
		self.assertFalse(locations.needs_location({"monsterKeys": ["a"], "masters": [], "bossSublistId": None}))

	def test_assumptions_match_the_java_enum(self):
		path = os.path.join(ROOT, "src", "main", "java", "com", "slayercompanion", "data", "requirement",
			"Assumption.java")
		with open(path, encoding="utf-8") as f:
			java = f.read()
		for name in locations_lint.ASSUMPTIONS:
			self.assertIn("\t" + name + ",", java)

	def test_committed_curated_files_have_sources(self):
		travel = load("travel.json")
		for m in travel["methods"]:
			self.assertRegex(m["source"], locations_lint.WIKI, m["id"])


if __name__ == "__main__":
	unittest.main()
