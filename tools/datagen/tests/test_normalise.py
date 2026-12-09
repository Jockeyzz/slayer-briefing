import unittest

from datagen import normalise


class AttackStyleTest(unittest.TestCase):
	def test_melee_types(self):
		self.assertEqual(normalise.attack_styles(["Stab"])[0], ["STAB"])
		self.assertEqual(normalise.attack_styles(["Melee (Slash)"])[0], ["SLASH"])
		self.assertEqual(normalise.attack_styles(["Crush (100% prayer penetration)"])[0], ["CRUSH"])
		self.assertEqual(normalise.attack_styles(["Melee"])[0], ["MELEE"])

	def test_ranged_magic_dragonfire(self):
		self.assertEqual(normalise.attack_styles(["Ranged", "Magic", "Dragonfire"])[0],
			["RANGED", "MAGIC", "DRAGONFIRE"])
		self.assertEqual(normalise.attack_styles(["Single and multi-target Ranged"])[0], ["RANGED"])
		self.assertEqual(normalise.attack_styles(["Magic (Bleed)"])[0], ["MAGIC"])

	def test_typeless_wins_over_its_qualifier(self):
		self.assertEqual(normalise.attack_styles(["Typeless Stab"])[0], ["TYPELESS"])
		self.assertEqual(normalise.attack_styles(["Typeless|Typeless Stab"])[0], ["TYPELESS"])

	def test_hybrid_and_unrecognised_are_other_never_guessed(self):
		self.assertEqual(normalise.attack_styles(["Magical melee"])[0], ["OTHER"])
		self.assertEqual(normalise.attack_styles(["Ranged magic"])[0], ["OTHER"])
		self.assertEqual(normalise.attack_styles(["Icy breath"])[0], ["OTHER"])
		self.assertEqual(normalise.attack_styles(["Curse"])[0], ["OTHER"])

	def test_split_on_br_and_pipe(self):
		self.assertEqual(normalise.attack_styles(["Ranged <br/> Typeless"])[0], ["RANGED", "TYPELESS"])

	def test_no_attack_values_and_control_characters(self):
		self.assertEqual(normalise.attack_styles(["N/A", "None", "n/a"]), ([], ["N/A", "None", "n/a"]))
		self.assertEqual(normalise.attack_styles(None), ([], []))
		styles, raw = normalise.attack_styles(["\x7f\x7f Magic", "Slash \x7f\x7f"])
		self.assertEqual(styles, ["SLASH", "MAGIC"])
		self.assertEqual(raw, ["Magic", "Slash"])

	def test_output_order_is_enum_order_and_unique(self):
		self.assertEqual(normalise.attack_styles(["Magic", "Stab", "Magic"])[0], ["STAB", "MAGIC"])


class PoisonTest(unittest.TestCase):
	def test_values(self):
		self.assertEqual(normalise.poison("No"), "NONE")
		self.assertEqual(normalise.poison("no"), "NONE")
		self.assertEqual(normalise.poison("Yes"), "POISON")
		self.assertEqual(normalise.poison("Yes (8)"), "POISON")
		self.assertEqual(normalise.poison("Yes ([[venom]])"), "VENOM")
		self.assertEqual(normalise.poison("Yes, Venom"), "VENOM")
		self.assertEqual(normalise.poison("[[Disease]] (10)"), "DISEASE")

	def test_unknown_stays_unknown(self):
		self.assertEqual(normalise.poison(None), "UNKNOWN")
		self.assertEqual(normalise.poison("N/A"), "UNKNOWN")
		self.assertEqual(normalise.poison("No (only when explodes)"), "UNKNOWN")
		self.assertEqual(normalise.poison("No, ([[venom]] if toggled)"), "UNKNOWN")


class FieldTest(unittest.TestCase):
	def test_cannon(self):
		self.assertEqual(normalise.tri_state_immune("Immune"), "yes")
		self.assertEqual(normalise.tri_state_immune("Not immune"), "no")
		self.assertEqual(normalise.tri_state_immune(None), "unknown")
		self.assertEqual(normalise.tri_state_immune("Sometimes"), "unknown")

	def test_weakness(self):
		self.assertIsNone(normalise.weakness(None))
		self.assertIsNone(normalise.weakness({"element": "none", "severity": 0}))
		self.assertEqual(normalise.weakness({"element": "fire", "severity": 50}), {"element": "FIRE", "percent": 50})

	def test_burn(self):
		self.assertIsNone(normalise.burn_immunity(None))
		self.assertEqual(normalise.burn_immunity("Weak"), "WEAK")

	def test_amount(self):
		self.assertIsNone(normalise.amount(-1))
		self.assertIsNone(normalise.amount(None))
		self.assertEqual(normalise.amount(0), 0)
		self.assertEqual(normalise.amount(130), 130)


class IdAndNameTest(unittest.TestCase):
	def test_id_list(self):
		self.assertEqual(normalise.id_list(["7241", "415, 11239", "beta1", "415"]), [415, 7241, 11239])
		self.assertEqual(normalise.id_list(None), [])

	def test_monster_key(self):
		self.assertEqual(normalise.monster_key("Abyssal demon", "Catacombs of Kourend"),
			"abyssal-demon#catacombs-of-kourend")
		self.assertEqual(normalise.monster_key("Kree'arra", ""), "kreearra")
		self.assertEqual(normalise.monster_key("Monkey (monster)", "Common"), "monkey-monster#common")
		self.assertEqual(normalise.monster_key("Greater abyssal demon", None), "greater-abyssal-demon")

	def test_task_name_key_matches_singular_and_plural(self):
		key = normalise.task_name_key
		self.assertEqual(key("Aviansie"), key("Aviansies"))
		self.assertEqual(key("Custodian Stalker"), key("Custodian Stalkers"))
		self.assertEqual(key("TzHaar"), key("Tzhaar"))
		self.assertEqual(key("Kalphite"), key("Kalphites"))
		self.assertNotEqual(key("Bosses"), key("Boss"))


if __name__ == "__main__":
	unittest.main()


class MaxHitTextTest(unittest.TestCase):
	def test_every_wiki_value_is_kept(self):
		# General Graardor: the calc keeps only the first infobox value.
		self.assertEqual("60 (melee), 35 (ranged)", normalise.max_hit_text(["60 (melee)", "35 (ranged)"], "60 (melee)"))

	def test_line_breaks_become_separators(self):
		# Chaos Fanatic: one wiki value with an HTML line break in it.
		self.assertEqual("21 (Magic attack), 31 (Special attack)",
			normalise.max_hit_text("21 (Magic attack)<br>31 (Special attack)", None))
		self.assertEqual("21 (Magic attack), 31 (Special attack)",
			normalise.max_hit_text(None, "21 (Magic attack)<br />31 (Special attack)"))

	def test_calc_value_when_the_wiki_has_none(self):
		self.assertEqual("8", normalise.max_hit_text(None, "8"))
		self.assertIsNone(normalise.max_hit_text([], None))

	def test_rendered_markup_is_removed(self):
		# Tormented demon: {{plainlist}}; TzKal-Zuk: a thin space and a reference marker.
		self.assertEqual("31 (auto), 45 (special)",
			normalise.max_hit_text('<div class="plainlist " >*31 (auto)*45 (special)</div>', None))
		self.assertEqual("148", normalise.max_hit_text("148&thinsp;'\"`UNIQ--ref-00000168-QINU`\"'", None))


class PlainTextTest(unittest.TestCase):
	def test_links_become_their_label(self):
		self.assertEqual("Yes (venom)", normalise.plain_text("Yes ([[venom]])"))
		self.assertEqual("Disease (8)", normalise.plain_text("[[Disease]] (8)"))
		self.assertEqual("Yes (venom)", normalise.plain_text("Yes ([[Venom|venom]])"))
		self.assertIsNone(normalise.plain_text(None))
