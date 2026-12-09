package com.slayercompanion.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.slayercompanion.data.requirement.SkillRequirement;
import java.util.Map;
import java.util.OptionalInt;
import net.runelite.api.Skill;
import org.junit.Test;

public class GameDataLookupTest
{
	private final GameData data = TestGameData.get();

	@Test
	public void taskLookupByKey()
	{
		SlayerTaskDef abyssal = data.task(TaskKey.of(42)).orElseThrow(AssertionError::new);
		assertEquals("Abyssal Demons", abyssal.getName());
		assertEquals(85, abyssal.getSlayerLevel());
		assertEquals("abyssal-demon#catacombs-of-kourend", data.representative(abyssal).get().getKey());
		assertEquals(abyssal.getMonsterKeys().size(), data.monstersFor(abyssal).size());

		SlayerTaskDef cerberus = data.task(TaskKey.of(98, OptionalInt.of(20))).orElseThrow(AssertionError::new);
		assertTrue(cerberus.isBoss());
		assertEquals("Cerberus", cerberus.getName());
		assertFalse(data.task(TaskKey.of(82)).isPresent());
	}

	@Test
	public void masterAndKonarLookups()
	{
		assertEquals(SlayerMaster.DURADEL, data.masterByGameId(5).orElse(null));
		assertEquals(SlayerMaster.NIEVE, data.master(SlayerMaster.STEVE).get().getSharesListOf().orElse(null));
		assertTrue(data.tasksAssignedBy(SlayerMaster.STEVE).isEmpty());
		assertTrue(data.tasksAssignedBy(SlayerMaster.DURADEL).stream()
			.anyMatch(t -> t.getKey().equals(TaskKey.of(42))));
		assertEquals("Catacombs of Kourend", data.konarArea(1).get().getName());
	}

	@Test
	public void monsterLookupByNpcId()
	{
		Monster m = data.monster("abyssal-demon#catacombs-of-kourend").orElseThrow(AssertionError::new);
		int npcId = m.getNpcIds().get(0);
		assertTrue(data.monstersByNpcId(npcId).contains(m));
		assertTrue(data.monstersByNpcId(-5).isEmpty());
		assertEquals(Poison.NONE, m.getPoison());
	}

	@Test
	public void equipmentResolvesVariantsToTheirRecord()
	{
		EquipmentItem whip = data.equipment(4151).orElseThrow(AssertionError::new);
		assertEquals("Abyssal whip", whip.getName());
		assertEquals(EquipmentSlot.WEAPON, whip.getSlot());
		assertEquals(82, whip.getOffence().getSlash());
		assertEquals("Whip", data.weaponCategory(whip.getWeaponCategory().get()).get().getName());
		assertEquals(new SkillRequirement(Skill.ATTACK, 70, false), whip.getRequirements().get().get(0));

		// A variant id that is not an item record resolves to its canonical record.
		Map.Entry<Integer, Integer> variant = data.variants().entrySet().stream()
			.filter(e -> !data.item(e.getKey()).isPresent()).findFirst().orElseThrow(AssertionError::new);
		assertEquals((int) variant.getValue(), data.equipment(variant.getKey()).get().getId());
		assertFalse(data.equipment(-1).isPresent());
	}

	@Test
	public void unknownRequirementsAreExplicit()
	{
		EquipmentItem lantern = data.item(26824).orElseThrow(AssertionError::new);
		assertFalse(lantern.getRequirements().isKnown());
		assertTrue(lantern.getRequirementCandidates().isPresent());
	}

	@Test
	public void slayerUnlocksIndexedByGameval()
	{
		assertEquals("Seeing Red", data.slayerUnlock("slayer_rewards_unlock_reddragons").get().getName());
	}
}
