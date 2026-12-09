import unittest

from datagen import ammo

ARROWS = """==Arrows and compatible bows==
{| class="wikitable"
! Arrow type
|-
|{{plinkt|Bronze arrow|txt=Bronze}}
|{{Members|no}}
|All
|1
| +7
|-
|{{plinkt|Rune arrow|txt=Rune}}
|{{Members|yes}}
|Yew or stronger
|40
| +49
|-
|{{plinkt|Ogre arrow|txt=Ogre}}
|{{Members|yes}}
|[[Ogre bow]] or [[comp ogre bow]]
|30
| +22
|-
|{{plinkt|Dragon arrow|txt=Dragon}}
|{{Members|yes}}
|[[Dark bow]], [[twisted bow]]
|60
| +60
|}
"""

AMMUNITION = """==Bolts==
{| class="wikitable"
|-
|{{plinkt|Bronze bolts|txt=Bronze}}||1||+10||x
|-
|{{plinkt|Kebbit bolts|txt=Kebbit}}<ref name="hc" group="n">Only able to be fired by the [[hunters' crossbow]]</ref>||50||+28||x
|-
|{{plinkt|Long kebbit bolts|txt=Long kebbit}}<ref name="hc" group="n">Only able to be fired by the [[hunters' crossbow]]</ref>||50||+38||x
|-
|{{plinkt|Runite bolts|txt=Runite}}||61||+115||x
|-
|{{plinkt|Castle wars bolts|txt=Castle Wars}}{{Refn|group=n|Only able to be fired in [[Castle Wars]]}}||64||+122||{{NA}}
|}
==Darts==
==Javelins==
{|
|-
|{{plinkt|Rune javelin|txt=Rune}}||65||+124||x
|}
"""

BOW = """==List of bows==
{| class="wikitable"
!Level
|-
|40
|{{plinkt|Yew shortbow}}
| +47
|Up to [[rune arrows]]
|{{members|yes}}
|-
|70
|{{plinkt|Crystal bow}}
| +100
|Uses charges
|{{members|yes}}
|-
|85
|{{plinkt|Twisted bow}}
| +70
|Up to [[dragon arrows]]
|{{members|yes}}
|-
|30
|{{plinkt|Ogre bow}}
| +38
|[[Ogre arrow]]s, [[brutal arrows]] up to [[Mithril brutal|mithril]]
|{{members|yes}}
|}
"""

CROSSBOW = """==Ammunition table==
{| class="wikitable"
|-
|61
|{{plinkt|Rune crossbow}}
| +90
|Up to [[runite bolt]]s
|-
|50
|{{plinkt|Hunters' crossbow}}
| +55
|[[Kebbit bolt]]s<br>[[Long kebbit bolt]]s
|-
|75
|{{plinkt|Heavy ballista}}
| +125
|[[Javelin]]s
|}
"""


def item(item_id, name, slot="AMMO", category=None, canonical=None, ranged_str=10):
	return {"id": item_id, "name": name, "version": "", "slot": slot, "weaponCategory": category,
		"canonicalId": canonical or item_id, "bonuses": {"rangedStr": ranged_str}, "offensive": {"ranged": 0}}


ITEMS = [
	item(882, "Bronze arrow"), item(892, "Rune arrow"), item(2866, "Ogre arrow"), item(11212, "Dragon arrow"),
	item(877, "Bronze bolts"), item(10158, "Kebbit bolts"), item(10159, "Long kebbit bolts"), item(9144, "Runite bolts"), item(30696, "Castle wars bolts"),
	item(830, "Rune javelin"),
	item(857, "Yew shortbow", "WEAPON", "BOW"), item(23983, "Crystal bow", "WEAPON", "BOW"),
	item(20997, "Twisted bow", "WEAPON", "BOW"), item(2883, "Ogre bow", "WEAPON", "BOW"),
	item(9185, "Rune crossbow", "WEAPON", "CROSSBOW"), item(26486, "Rune crossbow (or)", "WEAPON", "CROSSBOW", 9185),
	item(10156, "Hunters' crossbow", "WEAPON", "CROSSBOW"), item(19481, "Heavy ballista", "WEAPON", "CROSSBOW"),
	item(9705, "Training shortbow", "WEAPON", "BOW"), item(4151, "Abyssal whip", "WEAPON", "WHIP"),
]

PAGES = {"Arrows": ARROWS, "Ammunition": AMMUNITION, "Bow": BOW, "Crossbow (weapon)": CROSSBOW}
NO_CURATION = {"ammunition": [], "aliases": [], "weapons": []}


class AmmoTest(unittest.TestCase):
	def build(self, curated=NO_CURATION):
		weapons, diag = ammo.build(PAGES, curated, ITEMS)
		return {w["id"]: w for w in weapons}, diag

	def test_up_to_rule_uses_ammunition_levels(self):
		weapons, _ = self.build()
		self.assertEqual(weapons[857]["ammoIds"], [882, 892])
		self.assertEqual(weapons[20997]["ammoIds"], [882, 892, 11212])

	def test_exclusive_ammunition_only_for_its_weapons(self):
		weapons, _ = self.build()
		self.assertEqual(weapons[9185]["ammoIds"], [877, 9144])
		self.assertEqual(weapons[10156]["ammoIds"], [10158, 10159])

	def test_charges_fire_nothing(self):
		weapons, _ = self.build()
		self.assertFalse(weapons[23983]["firesAmmo"])
		self.assertEqual(weapons[23983]["ammoIds"], [])

	def test_whole_kind_and_canonical_inheritance(self):
		weapons, diag = self.build()
		self.assertEqual(weapons[19481]["ammoIds"], [830])
		self.assertEqual(weapons[26486]["ammoIds"], weapons[9185]["ammoIds"])
		self.assertEqual([d[0] for d in diag.inherited], [26486])

	def test_unnamed_weapon_is_unknown_and_prose_is_reported(self):
		weapons, diag = self.build()
		self.assertNotIn(9705, weapons)
		self.assertNotIn(4151, weapons)
		self.assertIn((9705, "Training shortbow", ""), diag.unknown_weapons)
		self.assertEqual([w for w, _ in diag.unparsed_weapon_cells], ["Ogre bow"])
		self.assertIn(30696, [a[0] for a in diag.unfired_ammo])

	def test_curated_list_replaces_prose(self):
		curated = {"ammunition": [], "aliases": [], "weapons": [
			{"weapon": "Ogre bow", "ammo": ["Ogre arrow"], "reason": "r", "source": "s"}]}
		weapons, diag = self.build(curated)
		self.assertEqual(weapons[2883]["ammoIds"], [2866])
		self.assertEqual(diag.unparsed_weapon_cells, [])

	def test_curated_entries_need_sources(self):
		with self.assertRaises(ValueError):
			self.build({"ammunition": [], "aliases": [], "weapons": [{"weapon": "Ogre bow", "ammo": ["Ogre arrow"]}]})
