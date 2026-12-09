package com.slayercompanion.player;

import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import com.slayercompanion.data.Spellbook;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * How game vars map to profile facts. Each mapping names its source; values with no source are absent rather than
 * guessed. Pure, so it is tested without a client.
 */
final class ProfileVars
{
	/**
	 * Varp holding SlayerUnlock {@code COL_BIT} n is {@code UNLOCK_VARPS[n / 32]}, bit {@code n % 32}. Source: cache
	 * rev243 — all 64 rows with bit &lt; 64 match the single-bit varbit of the same name on varps 1076/1344 (e.g.
	 * Seeing Red, bit 34 = varbit {@code SLAYER_UNLOCK_REDDRAGONS} = varp 1344 bit 2); bits 64-66 match
	 * {@code slayer_rewards_unlocks2} varbits (bit 65 "I see Dragons" = {@code slayer_unlock_longer_frost_dragons}).
	 */
	static final int[] UNLOCK_VARPS = {
		VarPlayerID.SLAYER_REWARDS_UNLOCKS, VarPlayerID.SLAYER_REWARDS_UNLOCKS1, VarPlayerID.SLAYER_REWARDS_UNLOCKS2,
	};

	/**
	 * Varbit {@code SPELLBOOK} value → book. Source: cache rev243 enum {@code SPELLBOOKS_SUB} (5280) maps 0-3 to
	 * spell lists 1982-1985, whose home teleports are Lumbridge, Edgeville, Lunar and Arceuus Home Teleport.
	 */
	private static final Spellbook[] SPELLBOOKS = {
		Spellbook.STANDARD, Spellbook.ANCIENT, Spellbook.LUNAR, Spellbook.ARCEUUS,
	};

	/** Varbit {@code IRONMAN} value → type, from the javadoc of deprecated {@code Varbits.ACCOUNT_TYPE}. */
	private static final AccountType[] ACCOUNT_TYPES = {
		AccountType.NORMAL, AccountType.IRONMAN, AccountType.ULTIMATE_IRONMAN, AccountType.HARDCORE_IRONMAN,
		AccountType.GROUP_IRONMAN, AccountType.HARDCORE_GROUP_IRONMAN, AccountType.UNRANKED_GROUP_IRONMAN,
	};

	/** A diary tier's varbit and the value that means "complete". */
	@Value
	static class DiaryVar
	{
		int varbit;
		int completeValue;
	}

	/**
	 * Diary completion varbits. {@code <REGION>_DIARY_<TIER>_COMPLETE} = 1 (core plugins, e.g. WikiDpsManager).
	 * Karamja easy/medium/hard use {@code ATJUN_*_DONE} = 2: cache rev243 script 56 (diary completion) tests
	 * exactly those values next to {@code KARAMJA_DIARY_ELITE_COMPLETE} = 1.
	 */
	static final ImmutableMap<Diary, DiaryVar> DIARIES = diaries();

	private ProfileVars()
	{
	}

	static Optional<Spellbook> spellbook(int value)
	{
		return value >= 0 && value < SPELLBOOKS.length ? Optional.of(SPELLBOOKS[value]) : Optional.empty();
	}

	/** Empty for a value outside the documented range; the caller decides the fallback. */
	static Optional<AccountType> accountType(int value)
	{
		return value >= 0 && value < ACCOUNT_TYPES.length ? Optional.of(ACCOUNT_TYPES[value]) : Optional.empty();
	}

	/** The varp holding an unlock bit; empty for bits beyond the known varps. */
	static OptionalInt unlockVarp(int bit)
	{
		int index = bit / 32;
		return bit >= 0 && index < UNLOCK_VARPS.length ? OptionalInt.of(UNLOCK_VARPS[index]) : OptionalInt.empty();
	}

	static boolean isUnlockBitSet(int varpValue, int bit)
	{
		return (varpValue & (1 << (bit % 32))) != 0;
	}

	private static ImmutableMap<Diary, DiaryVar> diaries()
	{
		ImmutableMap.Builder<Diary, DiaryVar> b = ImmutableMap.builder();
		put(b, DiaryRegion.ARDOUGNE, VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, VarbitID.ARDOUGNE_DIARY_MEDIUM_COMPLETE,
			VarbitID.ARDOUGNE_DIARY_HARD_COMPLETE, VarbitID.ARDOUGNE_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.DESERT, VarbitID.DESERT_DIARY_EASY_COMPLETE, VarbitID.DESERT_DIARY_MEDIUM_COMPLETE,
			VarbitID.DESERT_DIARY_HARD_COMPLETE, VarbitID.DESERT_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.FALADOR, VarbitID.FALADOR_DIARY_EASY_COMPLETE, VarbitID.FALADOR_DIARY_MEDIUM_COMPLETE,
			VarbitID.FALADOR_DIARY_HARD_COMPLETE, VarbitID.FALADOR_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.FREMENNIK, VarbitID.FREMENNIK_DIARY_EASY_COMPLETE, VarbitID.FREMENNIK_DIARY_MEDIUM_COMPLETE,
			VarbitID.FREMENNIK_DIARY_HARD_COMPLETE, VarbitID.FREMENNIK_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.KANDARIN, VarbitID.KANDARIN_DIARY_EASY_COMPLETE, VarbitID.KANDARIN_DIARY_MEDIUM_COMPLETE,
			VarbitID.KANDARIN_DIARY_HARD_COMPLETE, VarbitID.KANDARIN_DIARY_ELITE_COMPLETE);
		b.put(new Diary(DiaryRegion.KARAMJA, DiaryTier.EASY), new DiaryVar(VarbitID.ATJUN_EASY_DONE, 2));
		b.put(new Diary(DiaryRegion.KARAMJA, DiaryTier.MEDIUM), new DiaryVar(VarbitID.ATJUN_MED_DONE, 2));
		b.put(new Diary(DiaryRegion.KARAMJA, DiaryTier.HARD), new DiaryVar(VarbitID.ATJUN_HARD_DONE, 2));
		b.put(new Diary(DiaryRegion.KARAMJA, DiaryTier.ELITE), new DiaryVar(VarbitID.KARAMJA_DIARY_ELITE_COMPLETE, 1));
		put(b, DiaryRegion.KOUREND, VarbitID.KOUREND_DIARY_EASY_COMPLETE, VarbitID.KOUREND_DIARY_MEDIUM_COMPLETE,
			VarbitID.KOUREND_DIARY_HARD_COMPLETE, VarbitID.KOUREND_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.LUMBRIDGE, VarbitID.LUMBRIDGE_DIARY_EASY_COMPLETE, VarbitID.LUMBRIDGE_DIARY_MEDIUM_COMPLETE,
			VarbitID.LUMBRIDGE_DIARY_HARD_COMPLETE, VarbitID.LUMBRIDGE_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.MORYTANIA, VarbitID.MORYTANIA_DIARY_EASY_COMPLETE, VarbitID.MORYTANIA_DIARY_MEDIUM_COMPLETE,
			VarbitID.MORYTANIA_DIARY_HARD_COMPLETE, VarbitID.MORYTANIA_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.VARROCK, VarbitID.VARROCK_DIARY_EASY_COMPLETE, VarbitID.VARROCK_DIARY_MEDIUM_COMPLETE,
			VarbitID.VARROCK_DIARY_HARD_COMPLETE, VarbitID.VARROCK_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.WESTERN_PROVINCES, VarbitID.WESTERN_DIARY_EASY_COMPLETE,
			VarbitID.WESTERN_DIARY_MEDIUM_COMPLETE, VarbitID.WESTERN_DIARY_HARD_COMPLETE,
			VarbitID.WESTERN_DIARY_ELITE_COMPLETE);
		put(b, DiaryRegion.WILDERNESS, VarbitID.WILDERNESS_DIARY_EASY_COMPLETE,
			VarbitID.WILDERNESS_DIARY_MEDIUM_COMPLETE, VarbitID.WILDERNESS_DIARY_HARD_COMPLETE,
			VarbitID.WILDERNESS_DIARY_ELITE_COMPLETE);
		return b.build();
	}

	private static void put(ImmutableMap.Builder<Diary, DiaryVar> b, DiaryRegion region, int easy, int medium,
		int hard, int elite)
	{
		b.put(new Diary(region, DiaryTier.EASY), new DiaryVar(easy, 1));
		b.put(new Diary(region, DiaryTier.MEDIUM), new DiaryVar(medium, 1));
		b.put(new Diary(region, DiaryTier.HARD), new DiaryVar(hard, 1));
		b.put(new Diary(region, DiaryTier.ELITE), new DiaryVar(elite, 1));
	}
}
