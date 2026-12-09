import unittest

from datagen import runes

COMBOS = """==List of combination runes==
{| class="wikitable"
! Level
|-
| 6
| {{plinkt|Mist rune|txt=Mist}}
| {{plinkp|Air rune}} {{plinkp|Water rune}} || [[Air rune|Air]] and [[Water rune|Water]]
| {{plinkt|Mist battlestaff}} <sup>([[Mystic mist staff|mystic]])</sup>
|-
| 90
| {{plinkt|Aether rune|txt=Aether}}
| {{plinkp|Cosmic rune}} {{plinkp|Soul rune}} {{plinkp|Aether catalyst}} || x
| {{NA|colspan=2}}
|}
"""

STAVES = """==All elemental staves==
{| class="wikitable"
|-
| {{plinkp|Water rune}}
| {{plinkt|Staff of water}}
| {{plinkt|Water battlestaff}}
|}
==Comparison==
"""


def item(item_id, name, version=""):
	return {"id": item_id, "name": name, "version": version}


CACHE = {555: {"name": "Water rune"}, 556: {"name": "Air rune"}, 4695: {"name": "Mist rune"},
	564: {"name": "Cosmic rune", "tradeable": True}, 11696: {"name": "Cosmic rune"},
	566: {"name": "Soul rune", "tradeable": True}, 30843: {"name": "Aether rune"},
	9999: {"name": "Water rune", "noted": True}}
SPELLS = [{"runes": [{"name": "Water rune", "itemId": 555}]}]
ITEMS = [item(1383, "Staff of water"), item(1395, "Water battlestaff"), item(21006, "Kodai wand")]
PAGES = {"Combination runes": COMBOS, "Elemental staves": STAVES}


class RunesTest(unittest.TestCase):
	def test_combinations_count_as_their_rune_components(self):
		data = runes.build(PAGES, {"sources": []}, SPELLS, CACHE, ITEMS)
		self.assertEqual([(c["id"], c["counts"]) for c in data["combinationRunes"]], [(4695, [555, 556]), (30843, [564, 566])])

	def test_staves_and_curated_sources(self):
		curated = {"sources": [{"items": [{"name": "Kodai wand"}], "runes": ["Water rune"], "reason": "r", "source": "s"}]}
		data = runes.build(PAGES, curated, SPELLS, CACHE, ITEMS)
		self.assertEqual([(s["itemId"], s["provides"]) for s in data["itemSources"]],
			[(1383, [555]), (1395, [555]), (21006, [555])])

	def test_curated_needs_reason(self):
		with self.assertRaises(ValueError):
			runes.build(PAGES, {"sources": [{"items": [{"name": "Kodai wand"}], "runes": ["Water rune"]}]}, SPELLS,
				CACHE, ITEMS)

	def test_ambiguous_rune_name_fails(self):
		cache = dict(CACHE)
		cache[12000] = {"name": "Soul rune", "tradeable": True}
		with self.assertRaises(ValueError):
			runes.build(PAGES, {"sources": []}, SPELLS, cache, ITEMS)
