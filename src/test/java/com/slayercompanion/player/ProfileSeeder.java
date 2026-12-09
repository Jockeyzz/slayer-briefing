package com.slayercompanion.player;

import com.slayercompanion.fixtures.FakeClient;
import java.util.Map;
import java.util.OptionalInt;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarbitID;

/**
 * Writes a {@link PlayerProfile} into a {@link FakeClient} as the game stores it (levels, quest states, diary and
 * account varbits, slayer-unlock DB rows and their varp bits), so the real {@link PlayerProfileReader} reads it back.
 * All writes are quiet: the caller logs in afterwards, which makes every tracker read.
 */
public final class ProfileSeeder
{
	private ProfileSeeder()
	{
	}

	public static void seed(FakeClient fake, PlayerProfile profile)
	{
		for (Skill skill : Skill.values())
		{
			fake.setRealLevelQuietly(skill, profile.level(skill));
		}
		for (Map.Entry<Quest, QuestState> q : profile.getQuests().entrySet())
		{
			fake.setQuestState(q.getKey(), q.getValue());
		}
		for (Map.Entry<Diary, ProfileVars.DiaryVar> d : ProfileVars.DIARIES.entrySet())
		{
			fake.setVarbitQuietly(d.getValue().getVarbit(),
				profile.hasDiary(d.getKey()) ? d.getValue().getCompleteValue() : 0);
		}
		int accountValue = 0;
		for (int v = 0; v < 16; v++)
		{
			if (ProfileVars.accountType(v).map(t -> t == profile.getAccountType()).orElse(false))
			{
				accountValue = v;
				break;
			}
		}
		fake.setVarbitQuietly(VarbitID.IRONMAN, accountValue);
		for (int v = 0; v < 8; v++)
		{
			if (ProfileVars.spellbook(v).equals(profile.getSpellbook()))
			{
				fake.setVarbitQuietly(VarbitID.SPELLBOOK, v);
				break;
			}
		}
		fake.setWorldTypes(profile.isMembers() ? new WorldType[]{WorldType.MEMBERS} : new WorldType[0]);
		seedUnlocks(fake, profile);
	}

	/**
	 * Gives every unlocked row a bit of its own (the reader takes the bit from the row, so the numbering only has to
	 * be consistent) and sets that bit in its varp.
	 */
	private static void seedUnlocks(FakeClient fake, PlayerProfile profile)
	{
		int bit = 0;
		int[] varpValues = new int[ProfileVars.UNLOCK_VARPS.length];
		for (int row : profile.getSlayerUnlockRows())
		{
			OptionalInt varp = ProfileVars.unlockVarp(bit);
			if (!varp.isPresent())
			{
				throw new IllegalStateException("more unlocks than the known varps hold");
			}
			fake.addDbRowWithId(DBTableID.SlayerUnlock.ID, row, Map.of(DBTableID.SlayerUnlock.COL_BIT,
				new Object[]{bit}));
			varpValues[bit / 32] |= 1 << (bit % 32);
			bit++;
		}
		for (int i = 0; i < varpValues.length; i++)
		{
			fake.setVarpQuietly(ProfileVars.UNLOCK_VARPS[i], varpValues[i]);
		}
	}
}
