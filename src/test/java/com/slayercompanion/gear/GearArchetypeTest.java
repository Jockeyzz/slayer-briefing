package com.slayercompanion.gear;

import static org.junit.Assert.assertEquals;
import com.slayercompanion.requirement.RequirementStatus;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementContext;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.combat.DpsResult;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.effects.DamageRules;
import com.slayercompanion.data.AmmoRule;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;
import org.junit.Test;

/**
 * Every archetype against varied monsters: results only use owned, wearable items, respect the ammunition rules and
 * can damage the monster. Writes {@code build/reports/gear/loadouts.txt} for review by eye.
 */
public class GearArchetypeTest
{
	/** Demons, leafy, dragon, kraken, gargoyle, fire giant, undead, spectral, vampyre, wyvern, a cow, a wyrm. */
	static final ImmutableList<String> MONSTERS = ImmutableList.of(
		"abyssal-demon#standard", "kurask#normal", "turoth#mum", "black-dragon#level-227", "cave-kraken#cave-kraken",
		"gargoyle#basement", "hellhound#level-122", "fire-giant#level-86", "aberrant-spectre", "bloodveld#normal",
		"dust-devil#catacombs-of-kourend", "greater-demon#level-92", "smoke-devil", "vampyre-juvinate#level-54-darkmeyer",
		"skeletal-wyvern#1", "banshee", "ankou#level-75", "cow#1", "wyrm#attacking");

	private final GameData data = TestGameData.get();
	private final GearOptimizer optimizer = new GearOptimizer(data);

	@Test
	public void loadoutsAreOwnedWearableAndValid() throws IOException
	{
		StringBuilder report = new StringBuilder("Gear optimiser loadouts per archetype. No potions or "
			+ "prayers assumed, on task.\n\n");
		for (Archetype a : Archetypes.all())
		{
			for (String key : MONSTERS)
			{
				Monster monster = data.monster(key).get();
				GearRequest request = GearRequest.builder().owned(a.getItems()).profile(a.getProfile())
					.monster(monster).build();
				GearResult result = optimizer.optimise(request);
				String where = a.getName() + " vs " + key;
				report.append("== ").append(where).append('\n');
				for (Map.Entry<CombatStyle, StyleLoadout> e : result.getByStyle().entrySet())
				{
					check(where + " " + e.getKey(), request, e.getKey(), e.getValue());
					describe(report, e.getKey(), e.getValue());
				}
				if (result.getByStyle().isEmpty())
				{
					report.append("  (nothing owned can damage it)\n");
				}
				double max = result.getByStyle().values().stream().mapToDouble(s -> s.getDps().getDps()).max()
					.orElse(-1);
				assertEquals(where, max, result.getBest().map(s -> s.getDps().getDps()).orElse(-1.0), 0);
			}
		}
		Path dir = Paths.get("build", "reports", "gear");
		Files.createDirectories(dir);
		Files.write(dir.resolve("loadouts.txt"), report.toString().getBytes(StandardCharsets.UTF_8));
	}

	@Test
	public void maxedMainHasEveryStyleAgainstAnOrdinaryMonster()
	{
		GearResult r = optimizer.optimise(GearRequest.builder().owned(Archetypes.maxedMain().getItems())
			.profile(Archetypes.maxedMain().getProfile()).monster(data.monster("abyssal-demon#standard").get()).build());
		assertEquals(3, r.getByStyle().size());
	}

	private void check(String where, GearRequest request, CombatStyle style, StyleLoadout s)
	{
		Loadout loadout = s.getLoadout();
		DpsResult dps = s.getDps();
		assertTrue(where + " dps > 0", dps.getDps() > 0);
		assertTrue(where + " supported", dps.isSupported());
		assertEquals(where, style, dps.getCombatStyle());
		assertTrue(where + " can damage", DamageRules.canDamage(loadout, request.getMonster()));
		assertEquals(where + " notes", loadout.getItems().keySet(), s.getNotes().keySet());
		for (EquipmentItem item : loadout.getItems().values())
		{
			assertTrue(where + " owns " + item.getName(), request.getOwned().quantity(item.getId()) > 0
				|| request.getOwned().itemIds().stream().anyMatch(id -> data.equipment(id)
				.map(e -> e.getCanonicalId() == item.getId()).orElse(false)));
			assertTrue(where + " can wear " + item.getName(), item.getRequirements().isKnown());
			assertEquals(where + " can wear " + item.getName(), RequirementStatus.MET,
				RequirementEvaluator.all(item.getRequirements().get(),
					RequirementContext.of(request.getProfile(), request.getOwned())).getStatus());
			assertFalse(where + " " + item.getName() + " " + item.getVersion(), item.getEffects().isEmpty()
				&& item.getVersion().map(CandidatePool.NEEDS_CHARGES_VERSIONS::contains).orElse(false)
				&& !CandidatePool.rootsOfWorkingVersions(data).contains(item.getId()));
		}
		Optional<EquipmentItem> weapon = loadout.weapon();
		if (loadout.getSpell().isPresent())
		{
			assertTrue(where + " can cast " + loadout.getSpell().get().getName(), new SpellRules(data, request)
				.castable(loadout.getSpell().get(), loadout.weapon(), loadout.item(EquipmentSlot.SHIELD)));
			assertTrue(where + " level for " + loadout.getSpell().get().getName(),
				loadout.getSpell().get().getMagicLevel() <= request.getProfile().level(net.runelite.api.Skill.MAGIC));
		}
		if (weapon.isPresent() && weapon.get().isTwoHanded())
		{
			assertFalse(where + " shield with a two-handed weapon", loadout.item(EquipmentSlot.SHIELD).isPresent());
		}
		if (style == CombatStyle.RANGED && weapon.isPresent() && CandidatePool.usesAmmoRule(weapon.get()))
		{
			AmmoRule rule = data.ammoRule(weapon.get().getId()).get();
			Optional<EquipmentItem> ammo = loadout.item(EquipmentSlot.AMMO);
			if (rule.isFiresAmmo())
			{
				assertTrue(where + " fires " + ammo, ammo.isPresent() && rule.fires(ammo.get().getId()));
				assertTrue(where + " enough ammo", request.getOwned().quantity(ammo.get().getId())
					>= GearOptions.DEFAULTS.getMinAmmo());
			}
			else
			{
				assertFalse(where + " no projectile", ammo.map(CandidatePool::isProjectile).orElse(false));
			}
		}
	}

	private static void describe(StringBuilder out, CombatStyle style, StyleLoadout s)
	{
		DpsResult d = s.getDps();
		out.append(String.format("  %-6s %.3f dps  max hit %d  accuracy %.3f  %d ticks  style %s%s%s%n", style,
			d.getDps(), d.getMaxHit(), d.getAccuracy(), d.getAttackSpeedTicks(), s.getLoadout().getStyle().getName(),
			s.getLoadout().getSpell().map(sp -> "  spell " + sp.getName()).orElse(""),
			d.getBreakdown().getModifiers().isEmpty() ? "" : "  effects " + d.getBreakdown().getModifiers()));
		for (Map.Entry<EquipmentSlot, EquipmentItem> i : s.getLoadout().getItems().entrySet())
		{
			out.append(String.format("      %-7s %s%s — %s%n", i.getKey(), i.getValue().getName(),
				i.getValue().getVersion().map(v -> " (" + v + ")").orElse(""), s.getNotes().get(i.getKey())));
		}
	}
}
