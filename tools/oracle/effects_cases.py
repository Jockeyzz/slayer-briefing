#!/usr/bin/env python3
"""Write tools/oracle/cases/effects.json: oracle cases for every step-09 effect, each with and without the effect and
in its stacking combinations. Items are looked up by name (and version) in our equipment data, so a renamed item
fails loudly here rather than silently testing something else.

Usage (from the repository root), then generate the fixtures:
    python3 tools/oracle/effects_cases.py
    python3 tools/oracle/golden.py --effects tools/oracle/cases/effects.json effects
"""

import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import golden  # noqa: E402

ITEMS = golden.load(os.path.join(golden.DATA, "equipment.json"))["items"]
MAX = {"atk": 99, "str": 99, "def": 99, "ranged": 99, "magic": 99, "hp": 99, "prayer": 99}
MID = {"atk": 75, "str": 75, "def": 70, "ranged": 75, "magic": 75, "hp": 75, "prayer": 52}
CASES = []


def item(name, version=""):
	found = sorted(i["id"] for i in ITEMS if i["name"] == name and i["version"] == version)
	if not found:
		sys.exit("item %r version %r: no match" % (name, version))
	# Same name and version under several ids (minigame copies): the lowest id is the ordinary item.
	return found[0]


def case(group, name, monster, equipment, style, skills=MAX, task=False, wild=False, **extra):
	c = {"group": group, "name": name, "monster": monster, "skills": skills,
		"equipment": {slot: item(*i) if isinstance(i, tuple) else item(i) for slot, i in equipment.items()},
		"style": style, "buffs": {"onSlayerTask": task, "inWilderness": wild}}
	c.update(extra)
	CASES.append(c)


AUTOCAST = {"styleStance": "Autocast"}
WHIP = {"weapon": "Abyssal whip"}
RCB = {"weapon": "Rune crossbow", "ammo": ("Runite bolts", "Unpoisoned")}
FIRE_STAFF = {"weapon": "Staff of fire"}
WATER_STAFF = {"weapon": "Staff of water"}
MASK = ("Black mask", "(10)")
MASK_I = ("Black mask (i)", "(10)")
SALVE = "Salve amulet"
SALVE_E = "Salve amulet (e)"
SALVE_I = "Salve amulet(i)"
SALVE_EI = "Salve amulet(ei)"
FURY = "Amulet of fury"


def slayer_and_salve():
	g = "slayer"
	for task in (False, True):
		t = "on" if task else "off"
		case(g, "mask-whip-%s" % t, "abyssal-demon#standard", dict(WHIP, head=MASK), "Lash", task=task)
		case(g, "mask-rcb-%s" % t, "abyssal-demon#standard", dict(RCB, head=MASK), "Rapid", task=task)
		case(g, "mask-i-whip-%s" % t, "abyssal-demon#standard", dict(WHIP, head=MASK_I), "Lash", task=task)
		case(g, "mask-i-rcb-%s" % t, "abyssal-demon#standard", dict(RCB, head=MASK_I), "Rapid", task=task)
		case(g, "mask-i-fire-surge-%s" % t, "abyssal-demon#standard", dict(FIRE_STAFF, head=MASK_I), "Spell",
			task=task, spell="Fire Surge", **AUTOCAST)
		case(g, "mask-i-trident-%s" % t, "abyssal-demon#standard",
			{"weapon": ("Trident of the Seas", "Charged"), "head": MASK_I}, "Accurate", task=task)
	case(g, "mask-i-whip-mid-on", "kurask#normal", {"weapon": "Leaf-bladed sword", "head": MASK_I}, "Stab", MID,
		task=True)
	case(g, "mask-i-weakness-on", "fire-giant#level-86", dict(WATER_STAFF, head=MASK_I), "Spell", task=True,
		spell="Water Surge", **AUTOCAST)
	g = "salve"
	for neck in (SALVE, SALVE_E, SALVE_I, SALVE_EI):
		n = neck.replace(" ", "-").lower()
		case(g, "%s-whip-undead" % n, "ankou#level-75", dict(WHIP, neck=neck), "Lash")
		case(g, "%s-whip-living" % n, "abyssal-demon#standard", dict(WHIP, neck=neck), "Lash")
		case(g, "%s-rcb-undead" % n, "ankou#level-75", dict(RCB, neck=neck), "Rapid")
		case(g, "%s-fire-surge-undead" % n, "ankou#level-75", dict(FIRE_STAFF, neck=neck), "Spell",
			spell="Fire Surge", **AUTOCAST)
		case(g, "%s-mask-i-whip-undead-on" % n, "ankou#level-75", dict(WHIP, neck=neck, head=MASK_I), "Lash",
			task=True)
		case(g, "%s-mask-i-rcb-undead-on" % n, "ankou#level-75", dict(RCB, neck=neck, head=MASK_I), "Rapid",
			task=True)
		case(g, "%s-mask-i-fire-surge-undead-on" % n, "ankou#level-75", dict(FIRE_STAFF, neck=neck, head=MASK_I),
			"Spell", task=True, spell="Fire Surge", **AUTOCAST)
	case(g, "salve-ei-trident-undead", "ankou#level-75", {"weapon": ("Trident of the Seas", "Charged"),
		"neck": SALVE_EI}, "Accurate")
	case(g, "salve-ei-weakness-undead", "ankou#level-75", {"weapon": "Staff of air", "neck": SALVE_EI}, "Spell",
		spell="Wind Surge", **AUTOCAST)


def weakness():
	g = "weakness"
	case(g, "water-surge-fire-giant-100", "fire-giant#level-86", WATER_STAFF, "Spell", spell="Water Surge", **AUTOCAST)
	case(g, "fire-surge-fire-giant-none", "fire-giant#level-86", FIRE_STAFF, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "water-bolt-fire-giant-mid", "fire-giant#level-86", WATER_STAFF, "Spell", MID, spell="Water Bolt",
		**AUTOCAST)
	case(g, "fire-surge-ice-giant-100", "ice-giant#1", FIRE_STAFF, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "fire-strike-ice-giant-low", "ice-giant#1", FIRE_STAFF, "Spell", MID, spell="Fire Strike", **AUTOCAST)
	case(g, "wind-surge-aviansie-45", "aviansie#level-131", {"weapon": "Staff of air"}, "Spell", spell="Wind Surge",
		**AUTOCAST)
	case(g, "earth-surge-wyrm-50", "wyrm#idle", {"weapon": "Staff of earth"}, "Spell", spell="Earth Surge", **AUTOCAST)
	case(g, "water-surge-greater-demon-40", "greater-demon#level-100", WATER_STAFF, "Spell", spell="Water Surge",
		**AUTOCAST)
	case(g, "ice-barrage-fire-giant-ancient", "fire-giant#level-86", {"weapon": "Ancient staff"}, "Spell",
		spell="Ice Barrage", **AUTOCAST)
	case(g, "trident-fire-giant-powered", "fire-giant#level-86", {"weapon": ("Trident of the Seas", "Charged")},
		"Accurate")
	case(g, "fire-surge-kalphite-40", "kalphite-soldier#kalphite-lair", FIRE_STAFF, "Spell", spell="Fire Surge",
		**AUTOCAST)
	case(g, "earth-wave-skeleton-35-mid", "skeleton#level-21-1", {"weapon": "Staff of earth"}, "Spell", MID,
		spell="Earth Wave", **AUTOCAST)


def banes():
	g = "bane"
	for weapon, demon in ((("Silverlight", "Normal"), "abyssal-demon#standard"), ("Darklight", "greater-demon#level-100"),
			(("Arclight", "Charged"), "abyssal-demon#standard"), (("Arclight", "Inactive"), "black-demon#level-172"),
			("Emberlight", "abyssal-demon#standard")):
		n = (weapon if isinstance(weapon, str) else "-".join(weapon)).lower().replace(" ", "-")
		case(g, "%s-demon" % n, demon, {"weapon": weapon}, "Slash")
		case(g, "%s-not-demon" % n, "fire-giant#level-86", {"weapon": weapon}, "Slash")
		case(g, "%s-demon-mask-on" % n, demon, {"weapon": weapon, "head": MASK}, "Slash", task=True)
	case(g, "emberlight-duke-70", "duke-sucellus#post-quest-awake", {"weapon": "Emberlight"}, "Slash")
	case(g, "arclight-duke-70-mask", "duke-sucellus#post-quest-awake", {"weapon": ("Arclight", "Charged"),
		"head": MASK}, "Slash", task=True)
	case(g, "emberlight-demon-mid", "nechryael#normal", {"weapon": "Emberlight"}, "Slash", MID)
	scorch = {"weapon": "Scorching bow", "ammo": ("Rune arrow", "Unpoisoned")}
	case(g, "scorching-demon", "abyssal-demon#standard", scorch, "Rapid")
	case(g, "scorching-not-demon", "fire-giant#level-86", scorch, "Rapid")
	case(g, "scorching-demon-mask-i-on", "abyssal-demon#standard", dict(scorch, head=MASK_I), "Rapid", task=True)
	case(g, "scorching-duke", "duke-sucellus#post-quest-awake", scorch, "Rapid")
	case(g, "scorching-demon-mid", "bloodveld#normal", scorch, "Rapid", MID)
	for spell in ("Inferior Demonbane", "Superior Demonbane", "Dark Demonbane"):
		n = spell.split()[0].lower()
		case(g, "%s-demonbane-demon" % n, "abyssal-demon#standard", {"weapon": "Staff of fire"}, "Spell", spell=spell,
			**AUTOCAST)
	case(g, "superior-demonbane-duke", "duke-sucellus#post-quest-awake", {"weapon": "Staff of fire"}, "Spell",
		spell="Superior Demonbane", **AUTOCAST)
	case(g, "superior-demonbane-not-demon", "fire-giant#level-86", {"weapon": "Staff of fire"}, "Spell",
		spell="Superior Demonbane", **AUTOCAST)
	lance = {"weapon": "Dragon hunter lance"}
	dhcb = {"weapon": "Dragon hunter crossbow", "ammo": ("Runite bolts", "Unpoisoned")}
	wand = {"weapon": "Dragon hunter wand"}
	for monster in ("blue-dragon#1", "hydra", "vorkath#post-quest"):
		m = monster.split("#")[0]
		case(g, "lance-%s" % m, monster, lance, "Lunge")
		case(g, "dhcb-%s" % m, monster, dhcb, "Rapid")
		case(g, "dhw-fire-surge-%s" % m, monster, wand, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "lance-not-dragon", "abyssal-demon#standard", lance, "Lunge")
	case(g, "dhcb-not-dragon", "abyssal-demon#standard", dhcb, "Rapid")
	case(g, "dhw-not-dragon", "abyssal-demon#standard", wand, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "lance-dragon-mask-on", "blue-dragon#1", dict(lance, head=MASK), "Lunge", task=True)
	case(g, "dhcb-dragon-mask-i-on", "blue-dragon#1", dict(dhcb, head=MASK_I), "Rapid", task=True)
	case(g, "dhw-dragon-mask-i-on", "blue-dragon#1", dict(wand, head=MASK_I), "Spell", task=True,
		spell="Water Surge", **AUTOCAST)
	case(g, "lance-vorkath-salve-ei", "vorkath#post-quest", dict(lance, neck=SALVE_EI), "Lunge")
	case(g, "dhcb-vorkath-salve-ei", "vorkath#post-quest", dict(dhcb, neck=SALVE_EI), "Rapid")
	case(g, "dhw-vorkath-salve-i", "vorkath#post-quest", dict(wand, neck=SALVE_I), "Spell", spell="Fire Surge",
		**AUTOCAST)
	case(g, "lance-dragon-mid", "blue-dragon#2", lance, "Lunge", MID)


def damage_rules():
	g = "rules"
	turoth = "turoth#child"
	case(g, "leaf-sword-turoth", turoth, {"weapon": "Leaf-bladed sword"}, "Stab")
	case(g, "leaf-spear-kurask", "kurask#normal", {"weapon": "Leaf-bladed spear"}, "Lunge")
	case(g, "leaf-axe-kurask", "kurask#normal", {"weapon": "Leaf-bladed battleaxe"}, "Hack")
	case(g, "leaf-axe-kurask-mask-on", "kurask#normal", {"weapon": "Leaf-bladed battleaxe", "head": MASK}, "Hack",
		task=True)
	case(g, "leaf-axe-turoth-mid", turoth, {"weapon": "Leaf-bladed battleaxe"}, "Hack", MID)
	case(g, "leaf-axe-not-leafy", "abyssal-demon#standard", {"weapon": "Leaf-bladed battleaxe"}, "Hack")
	case(g, "whip-kurask", "kurask#normal", WHIP, "Lash")
	case(g, "broad-bolts-kurask", "kurask#normal", {"weapon": "Rune crossbow", "ammo": "Broad bolts"}, "Rapid")
	case(g, "amethyst-broad-turoth", turoth, {"weapon": "Rune crossbow", "ammo": "Amethyst broad bolts"}, "Rapid")
	case(g, "broad-arrows-turoth", turoth, {"weapon": "Magic shortbow", "ammo": "Broad arrows"}, "Rapid")
	case(g, "rune-bolts-turoth", turoth, RCB, "Rapid")
	case(g, "magic-dart-kurask", "kurask#normal", {"weapon": "Slayer's staff"}, "Spell", spell="Magic Dart", **AUTOCAST)
	case(g, "fire-surge-kurask", "kurask#normal", FIRE_STAFF, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "whip-aviansie", "aviansie#level-131", WHIP, "Lash")
	case(g, "halberd-aviansie", "aviansie#level-131", {"weapon": "Dragon halberd"}, "Swipe")
	case(g, "rcb-aviansie", "aviansie#level-131", RCB, "Rapid")
	case(g, "whip-kraken", "kraken#kraken", WHIP, "Lash")
	case(g, "rcb-kraken", "kraken#kraken", RCB, "Rapid")
	case(g, "rcb-cave-kraken", "cave-kraken#cave-kraken", RCB, "Rapid")
	case(g, "rcb-cave-kraken-mid", "cave-kraken#cave-kraken", RCB, "Rapid", MID)
	case(g, "fire-surge-kraken", "kraken#kraken", FIRE_STAFF, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "whip-zulrah", "zulrah#serpentine", WHIP, "Lash")
	case(g, "rcb-dusk", "dusk#first-form", RCB, "Rapid")
	case(g, "whip-dusk", "dusk#first-form", WHIP, "Lash")
	case(g, "rcb-cyclops", "cyclops#level-106", RCB, "Rapid")
	case(g, "whip-zogre", "zogre", WHIP, "Lash")
	case(g, "rcb-zogre-mid", "zogre", RCB, "Rapid", MID)
	case(g, "crumble-undead-zogre", "zogre", FIRE_STAFF, "Spell", spell="Crumble Undead", **AUTOCAST)
	case(g, "fire-surge-zogre", "zogre", FIRE_STAFF, "Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "whip-zogre-salve", "zogre", dict(WHIP, neck=SALVE), "Lash")
	vamp2 = "vampyre-juvinate#level-50-in-aid-of-the-myreque"
	vamp3 = "vyrewatch#level-105"
	vamp1 = "vampyre-juvenile#darkmeyer"
	ivandis = {"weapon": "Ivandis flail"}
	blister = {"weapon": "Blisterwood flail"}
	for monster, tag in ((vamp1, "t1"), (vamp2, "t2"), (vamp3, "t3")):
		case(g, "whip-%s" % tag, monster, WHIP, "Lash")
		case(g, "ivandis-%s" % tag, monster, ivandis, "Pound")
		case(g, "blisterwood-%s" % tag, monster, blister, "Pound")
		case(g, "whip-efaritay-%s" % tag, monster, dict(WHIP, ring="Efaritay's aid"), "Lash")
		case(g, "blisterwood-efaritay-%s" % tag, monster, dict(blister, ring="Efaritay's aid"), "Pound")
		case(g, "silverlight-%s" % tag, monster, {"weapon": ("Silverlight", "Normal")}, "Slash")
		case(g, "rcb-%s" % tag, monster, RCB, "Rapid")
	case(g, "blisterwood-t3-mask-efaritay-on", vamp3, dict(blister, ring="Efaritay's aid", head=MASK), "Pound",
		task=True)
	case(g, "ivandis-t2-mid", vamp2, ivandis, "Pound", MID)
	case(g, "silverlight-efaritay-t1", vamp1, {"weapon": ("Silverlight", "Normal"), "ring": "Efaritay's aid"}, "Slash")
	case(g, "silverlight-efaritay-t2", vamp2, {"weapon": ("Silverlight", "Normal"), "ring": "Efaritay's aid"}, "Slash")


def sets_and_weapons():
	g = "gear"
	void_melee = {"head": ("Void melee helm", "Normal"), "body": ("Void knight top", "Normal"),
		"legs": ("Void knight robe", "Normal"), "hands": ("Void knight gloves", "Normal")}
	elite = {"body": ("Elite void top", "Normal"), "legs": ("Elite void robe", "Normal")}
	case(g, "void-melee-whip", "abyssal-demon#standard", dict(WHIP, **void_melee), "Lash")
	case(g, "void-melee-whip-mid", "abyssal-demon#standard", dict(WHIP, **void_melee), "Lash", MID)
	case(g, "void-melee-no-helm", "abyssal-demon#standard", dict(WHIP, **dict(void_melee, head=("Void ranger helm", "Normal"))), "Lash")
	case(g, "void-melee-salve", "ankou#level-75", dict(WHIP, neck=SALVE, **void_melee), "Lash")
	void_ranged = dict(void_melee, head=("Void ranger helm", "Normal"))
	case(g, "void-ranged-rcb", "abyssal-demon#standard", dict(RCB, **void_ranged), "Rapid")
	case(g, "elite-void-ranged-rcb", "abyssal-demon#standard", dict(RCB, **dict(void_ranged, **elite)), "Rapid")
	case(g, "elite-void-ranged-rcb-mid", "abyssal-demon#standard", dict(RCB, **dict(void_ranged, **elite)), "Rapid",
		MID)
	void_mage = dict(void_melee, head=("Void mage helm", "Normal"))
	case(g, "void-mage-fire-surge", "abyssal-demon#standard", dict(FIRE_STAFF, **void_mage), "Spell",
		spell="Fire Surge", **AUTOCAST)
	case(g, "elite-void-mage-fire-surge", "abyssal-demon#standard", dict(FIRE_STAFF, **dict(void_mage, **elite)),
		"Spell", spell="Fire Surge", **AUTOCAST)
	case(g, "elite-void-mage-trident", "abyssal-demon#standard", dict({"weapon": ("Trident of the Seas", "Charged")},
		**dict(void_mage, **elite)), "Accurate")
	tbow = {"weapon": "Twisted bow", "ammo": ("Dragon arrow", "Unpoisoned")}
	for monster in ("abyssal-demon#standard", "hydra", "lizardman-shaman#standard", "duke-sucellus#post-quest-awake",
			"tzkal-zuk#normal", "skeletal-mystic#normal", "vorkath#post-quest", "wyrm#idle"):
		case(g, "tbow-%s" % monster.split("#")[0], monster, tbow, "Rapid")
	case(g, "tbow-hydra-mask-i-on", "hydra", dict(tbow, head=MASK_I), "Rapid", task=True)
	case(g, "tbow-vorkath-salve-ei", "vorkath#post-quest", dict(tbow, neck=SALVE_EI), "Rapid")
	crystal_bow = {"weapon": ("Bow of Faerdhinen", "Charged")}
	helm = ("Crystal helm", "Active")
	body = ("Crystal body", "Active")
	legs = ("Crystal legs", "Active")
	case(g, "bowfa-no-crystal", "abyssal-demon#standard", crystal_bow, "Rapid")
	case(g, "bowfa-crystal-helm", "abyssal-demon#standard", dict(crystal_bow, head=helm), "Rapid")
	case(g, "bowfa-crystal-body-legs", "abyssal-demon#standard", dict(crystal_bow, body=body, legs=legs), "Rapid")
	case(g, "bowfa-crystal-full", "abyssal-demon#standard", dict(crystal_bow, head=helm, body=body, legs=legs), "Rapid")
	case(g, "bowfa-crystal-full-mid", "abyssal-demon#standard", dict(crystal_bow, head=helm, body=body, legs=legs),
		"Rapid", MID)
	case(g, "bowfa-crystal-body-legs-mask-i-on", "abyssal-demon#standard", dict(crystal_bow, head=MASK_I, body=body,
		legs=legs), "Rapid", task=True)
	case(g, "crystal-bow-crystal-full", "abyssal-demon#standard", {"weapon": ("Crystal bow", "Active"), "head": helm,
		"body": body, "legs": legs}, "Rapid")
	case(g, "rcb-crystal-full", "abyssal-demon#standard", dict(RCB, head=helm, body=body, legs=legs), "Rapid")
	inq = {"head": "Inquisitor's great helm", "body": "Inquisitor's hauberk", "legs": "Inquisitor's plateskirt"}
	maul = {"weapon": "Elder maul"}
	case(g, "inquisitor-full-maul", "abyssal-demon#standard", dict(maul, **inq), "Pound")
	case(g, "inquisitor-helm-maul", "abyssal-demon#standard", dict(maul, head=inq["head"]), "Pound")
	case(g, "inquisitor-body-legs-maul", "abyssal-demon#standard", dict(maul, body=inq["body"], legs=inq["legs"]),
		"Pound")
	case(g, "inquisitor-full-maul-mid", "ankou#level-75", dict(maul, **inq), "Pound", MID)
	case(g, "inquisitor-full-whip-slash", "abyssal-demon#standard", dict(WHIP, **inq), "Lash")
	case(g, "inquisitor-full-mask-on", "abyssal-demon#standard", dict(maul, **dict(inq, head=MASK)), "Pound", task=True)
	obsidian = {"head": "Obsidian helmet", "body": "Obsidian platebody", "legs": "Obsidian platelegs"}
	ketom = {"weapon": "Tzhaar-ket-om"}
	case(g, "obsidian-set-ketom", "abyssal-demon#standard", dict(ketom, **obsidian), "Pummel")
	case(g, "berserker-ketom", "abyssal-demon#standard", dict(ketom, neck="Berserker necklace"), "Pummel")
	case(g, "obsidian-set-berserker-ketom", "abyssal-demon#standard", dict(ketom, neck="Berserker necklace",
		**obsidian), "Pummel")
	case(g, "obsidian-set-berserker-xilak-mid", "abyssal-demon#standard", {"weapon": "Toktz-xil-ak",
		"neck": "Berserker necklace", **obsidian}, "Lunge", MID)
	case(g, "obsidian-set-whip", "abyssal-demon#standard", dict(WHIP, **obsidian), "Lash")
	case(g, "obsidian-berserker-mask-on", "abyssal-demon#standard", dict(ketom, neck="Berserker necklace",
		**dict(obsidian, head=MASK)), "Pummel", task=True)
	keris = {"weapon": ("Keris", "Unpoisoned")}
	case(g, "keris-kalphite", "kalphite-soldier#kalphite-lair", keris, "Lunge")
	case(g, "keris-kalphite-worker-mid", "kalphite-worker", keris, "Lunge", MID)
	case(g, "keris-not-kalphite", "abyssal-demon#standard", keris, "Lunge")
	case(g, "keris-kalphite-mask-on", "kalphite-soldier#kalphite-lair", dict(keris, head=MASK), "Lunge", task=True)
	case(g, "keris-kalphite-stab", "kalphite-soldier#kalphite-cave-task-only", keris, "Stab")
	for wild in (False, True):
		w = "wild" if wild else "notwild"
		case(g, "viggora-%s" % w, "revenant-demon", {"weapon": ("Viggora's chainmace", "Charged")}, "Pummel", wild=wild)
		case(g, "craws-%s" % w, "revenant-demon", {"weapon": ("Craw's bow", "Charged")}, "Rapid", wild=wild)
		case(g, "accursed-%s" % w, "revenant-demon", {"weapon": ("Accursed sceptre", "Charged")}, "Accurate",
			wild=wild)
	case(g, "craws-wild-mask-i-on", "revenant-demon", {"weapon": ("Craw's bow", "Charged"), "head": MASK_I}, "Rapid",
		wild=True, task=True)
	case(g, "viggora-wild-salve-ei", "revenant-demon", {"weapon": ("Viggora's chainmace", "Charged"),
		"neck": SALVE_EI}, "Pummel", wild=True)
	case(g, "accursed-wild-mask-i-on", "revenant-demon", {"weapon": ("Accursed sceptre", "Charged"), "head": MASK_I},
		"Accurate", wild=True, task=True)
	case(g, "webweaver-wild-mid", "revenant-demon", {"weapon": ("Webweaver bow", "Charged")}, "Rapid", MID, wild=True)


def magic_gear():
	g = "magic"
	case(g, "smoke-staff-fire-surge", "abyssal-demon#standard", {"weapon": "Smoke battlestaff"}, "Spell",
		spell="Fire Surge", **AUTOCAST)
	case(g, "mystic-smoke-fire-bolt-mid", "abyssal-demon#standard", {"weapon": "Mystic smoke staff"}, "Spell", MID,
		spell="Fire Bolt", **AUTOCAST)
	case(g, "smoke-staff-ice-barrage", "abyssal-demon#standard", {"weapon": "Smoke battlestaff"}, "Spell",
		spell="Ice Barrage", **AUTOCAST)
	case(g, "smoke-staff-weakness-mask-i-on", "ice-giant#1", {"weapon": "Smoke battlestaff", "head": MASK_I}, "Spell",
		task=True, spell="Fire Surge", **AUTOCAST)
	case(g, "smoke-staff-salve-ei", "ankou#level-75", {"weapon": "Smoke battlestaff", "neck": SALVE_EI}, "Spell",
		spell="Fire Surge", **AUTOCAST)
	tome_fire = ("Tome of Fire", "Charged")
	tome_water = ("Tome of Water", "Charged")
	tome_earth = ("Tome of Earth", "Charged")
	case(g, "tome-fire-fire-surge", "abyssal-demon#standard", dict(FIRE_STAFF, shield=tome_fire), "Spell",
		spell="Fire Surge", **AUTOCAST)
	case(g, "tome-fire-water-surge", "abyssal-demon#standard", dict(WATER_STAFF, shield=tome_fire), "Spell",
		spell="Water Surge", **AUTOCAST)
	case(g, "tome-fire-weakness", "ice-giant#1", dict(FIRE_STAFF, shield=tome_fire), "Spell", spell="Fire Surge",
		**AUTOCAST)
	case(g, "tome-fire-weakness-mask-i-on", "ice-giant#1", dict(FIRE_STAFF, shield=tome_fire, head=MASK_I), "Spell",
		task=True, spell="Fire Surge", **AUTOCAST)
	case(g, "tome-water-water-surge", "fire-giant#level-86", dict(WATER_STAFF, shield=tome_water), "Spell",
		spell="Water Surge", **AUTOCAST)
	case(g, "tome-water-ice-barrage", "abyssal-demon#standard", {"weapon": "Ancient staff", "shield": tome_water},
		"Spell", spell="Ice Barrage", **AUTOCAST)
	case(g, "tome-earth-earth-wave-mid", "wyrm#idle", {"weapon": "Staff of earth", "shield": tome_earth}, "Spell", MID,
		spell="Earth Wave", **AUTOCAST)
	gauntlets = "Chaos gauntlets"
	case(g, "chaos-gauntlets-fire-bolt", "abyssal-demon#standard", dict(FIRE_STAFF, hands=gauntlets), "Spell",
		spell="Fire Bolt", **AUTOCAST)
	case(g, "chaos-gauntlets-fire-surge", "abyssal-demon#standard", dict(FIRE_STAFF, hands=gauntlets), "Spell",
		spell="Fire Surge", **AUTOCAST)
	case(g, "chaos-gauntlets-water-bolt-weakness", "fire-giant#level-86", dict(WATER_STAFF, hands=gauntlets), "Spell",
		spell="Water Bolt", **AUTOCAST)
	case(g, "chaos-gauntlets-earth-bolt-mid", "abyssal-demon#standard", {"weapon": "Staff of earth",
		"hands": gauntlets}, "Spell", MID, spell="Earth Bolt", **AUTOCAST)
	case(g, "chaos-gauntlets-smoke-fire-bolt", "abyssal-demon#standard", {"weapon": "Smoke battlestaff",
		"hands": gauntlets}, "Spell", spell="Fire Bolt", **AUTOCAST)
	estaff = {"weapon": "Slayer's staff (e)"}
	for task in (False, True):
		t = "on" if task else "off"
		case(g, "slayers-staff-e-dart-%s" % t, "abyssal-demon#standard", estaff, "Spell", task=task,
			spell="Magic Dart", **AUTOCAST)
		case(g, "slayers-staff-e-dart-mask-i-%s" % t, "abyssal-demon#standard", dict(estaff, head=MASK_I), "Spell",
			task=task, spell="Magic Dart", **AUTOCAST)
	case(g, "slayers-staff-e-dart-mid-on", "kurask#normal", estaff, "Spell", MID, task=True, spell="Magic Dart",
		**AUTOCAST)
	case(g, "slayers-staff-dart-on", "abyssal-demon#standard", {"weapon": "Slayer's staff"}, "Spell", task=True,
		spell="Magic Dart", **AUTOCAST)
	sang = {"weapon": ("Sanguinesti staff", "Charged")}
	case(g, "sanguinesti", "abyssal-demon#standard", sang, "Accurate")
	case(g, "sanguinesti-mid", "abyssal-demon#standard", sang, "Accurate", dict(MID, magic=82))
	case(g, "sanguinesti-mask-i-on", "abyssal-demon#standard", dict(sang, head=MASK_I), "Accurate", task=True)
	case(g, "sanguinesti-salve-ei", "ankou#level-75", dict(sang, neck=SALVE_EI), "Accurate")
	case(g, "holy-sanguinesti-elite-void", "abyssal-demon#standard", {"weapon": ("Holy sanguinesti staff", "Charged"),
		"head": ("Void mage helm", "Normal"), "body": ("Elite void top", "Normal"),
		"legs": ("Elite void robe", "Normal"), "hands": ("Void knight gloves", "Normal")}, "Accurate")


def main():
	slayer_and_salve()
	weakness()
	banes()
	damage_rules()
	sets_and_weapons()
	magic_gear()
	path = os.path.join(golden.ORACLE, "cases", "effects.json")
	with open(path, "w", encoding="utf-8") as f:
		f.write("[\n" + ",\n".join(json.dumps(c, sort_keys=True) for c in CASES) + "\n]\n")
	print("wrote %s: %d cases" % (os.path.relpath(path, golden.ROOT), len(CASES)))


if __name__ == "__main__":
	main()
