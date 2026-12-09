package com.slayercompanion.fixtures;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.AccountType;
import com.slayercompanion.player.Diary;
import com.slayercompanion.player.PlayerProfile;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;

/**
 * Loads player archetype fixtures. Every item entry is checked: equipment entries must match
 * {@code equipment.json} by id, name and version; other items must name the RuneLite {@code gameval.ItemID}
 * constant whose value is the id. Quests resolve through {@link Quest#getName()}.
 */
public final class Archetypes
{
	public static final ImmutableList<String> NAMES =
		ImmutableList.of("fresh-ironman", "mid-main", "mid-ironman", "maxed-main");

	private Archetypes()
	{
	}

	public static Archetype freshIronman()
	{
		return load("fresh-ironman");
	}

	public static Archetype midMain()
	{
		return load("mid-main");
	}

	public static Archetype midIronman()
	{
		return load("mid-ironman");
	}

	public static Archetype maxedMain()
	{
		return load("maxed-main");
	}

	public static ImmutableList<Archetype> all()
	{
		ImmutableList.Builder<Archetype> out = ImmutableList.builder();
		NAMES.forEach(n -> out.add(load(n)));
		return out.build();
	}

	public static Archetype load(String name)
	{
		return load(name, TestGameData.get());
	}

	static Archetype load(String name, GameData data)
	{
		JsonObject root = read(name);
		String where = "profiles/" + name + ".json";
		PlayerProfile.PlayerProfileBuilder profile = PlayerProfile.builder()
			.accountType(AccountType.valueOf(root.get("accountType").getAsString()))
			.members(root.get("members").getAsBoolean())
			.combatLevel(root.get("combatLevel").getAsInt())
			.spellbook(Optional.of(Spellbook.valueOf(root.get("spellbook").getAsString())));

		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("levels").entrySet())
		{
			profile.level(Skill.valueOf(e.getKey()), e.getValue().getAsInt());
		}

		if (flag(root, "allQuestsFinished"))
		{
			for (Quest q : Quest.values())
			{
				profile.quest(q, QuestState.FINISHED);
			}
		}
		JsonObject quests = root.getAsJsonObject("quests");
		for (String state : new String[]{"FINISHED", "IN_PROGRESS"})
		{
			for (JsonElement q : quests.getAsJsonArray(state))
			{
				profile.quest(quest(q.getAsString(), where), QuestState.valueOf(state));
			}
		}

		if (flag(root, "allDiaries"))
		{
			for (DiaryRegion region : DiaryRegion.values())
			{
				for (DiaryTier tier : DiaryTier.values())
				{
					profile.diary(new Diary(region, tier));
				}
			}
		}
		for (JsonElement d : root.getAsJsonArray("diaries"))
		{
			JsonObject o = d.getAsJsonObject();
			profile.diary(new Diary(DiaryRegion.valueOf(o.get("region").getAsString()),
				DiaryTier.valueOf(o.get("tier").getAsString())));
		}

		if (flag(root, "allSlayerUnlocks"))
		{
			data.slayerUnlocks().forEach(u -> profile.slayerUnlockRow(u.getUnlockRow()));
		}
		for (JsonElement u : root.getAsJsonArray("slayerUnlocks"))
		{
			SlayerUnlockRequirement unlock = data.slayerUnlock(u.getAsString())
				.orElseThrow(() -> new IllegalStateException(where + ": unknown slayer unlock " + u));
			profile.slayerUnlockRow(unlock.getUnlockRow());
		}
		for (Map.Entry<String, JsonElement> v : root.getAsJsonObject("varbits").entrySet())
		{
			profile.varbit(v.getKey(), v.getValue().getAsInt());
		}

		OwnedItems.Builder items = OwnedItems.builder();
		JsonElement captured = root.get("bankCapturedAt");
		if (captured != null && !captured.isJsonNull())
		{
			items.bankCapturedAt(Instant.parse(captured.getAsString()));
		}
		for (Map.Entry<String, JsonElement> storage : root.getAsJsonObject("items").entrySet())
		{
			ItemStorage s = ItemStorage.valueOf(storage.getKey());
			items.seen(s);
			for (JsonElement e : storage.getValue().getAsJsonArray())
			{
				JsonObject o = e.getAsJsonObject();
				int id = o.get("id").getAsInt();
				checkItem(o, id, data, where + " " + s);
				items.add(s, id, o.get("qty").getAsInt());
			}
		}

		return new Archetype(name, root.get("description").getAsString(), profile.build(), items.build());
	}

	private static void checkItem(JsonObject o, int id, GameData data, String where)
	{
		if (o.has("name") == o.has("gameval"))
		{
			throw new IllegalStateException(where + ": item " + id + " needs exactly one of name / gameval");
		}
		if (o.has("name"))
		{
			EquipmentItem item = data.item(id)
				.orElseThrow(() -> new IllegalStateException(where + ": item " + id + " is not in equipment.json"));
			String version = o.has("version") ? o.get("version").getAsString() : "";
			if (!item.getName().equals(o.get("name").getAsString()) || !item.getVersion().orElse("").equals(version))
			{
				throw new IllegalStateException(where + ": item " + id + " is " + item.getName() + " / "
					+ item.getVersion().orElse("") + " in equipment.json, fixture says " + o);
			}
		}
		else
		{
			String constant = o.get("gameval").getAsString();
			int value;
			try
			{
				value = ItemID.class.getField(constant).getInt(null);
			}
			catch (ReflectiveOperationException e)
			{
				throw new IllegalStateException(where + ": no gameval ItemID." + constant, e);
			}
			if (value != id)
			{
				throw new IllegalStateException(where + ": ItemID." + constant + " is " + value + ", fixture says " + id);
			}
		}
		if (o.get("qty").getAsInt() <= 0)
		{
			throw new IllegalStateException(where + ": item " + id + " quantity must be positive");
		}
	}

	private static Quest quest(String name, String where)
	{
		for (Quest q : Quest.values())
		{
			if (q.getName().equals(name))
			{
				return q;
			}
		}
		throw new IllegalStateException(where + ": no RuneLite quest named \"" + name + "\"");
	}

	private static boolean flag(JsonObject root, String key)
	{
		return root.has(key) && root.get(key).getAsBoolean();
	}

	private static JsonObject read(String name)
	{
		InputStream in = Archetypes.class.getResourceAsStream("/profiles/" + name + ".json");
		if (in == null)
		{
			throw new IllegalArgumentException("no profile fixture " + name);
		}
		try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			return TestGameData.gson().fromJson(r, JsonObject.class);
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}
}
