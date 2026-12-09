package com.slayercompanion.combat;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Stance;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.WeaponCategory;
import com.slayercompanion.data.WeaponStyle;
import com.slayercompanion.player.PlayerProfile;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.Value;
import net.runelite.api.Skill;

/**
 * One golden DPS case from {@code src/test/resources/golden/*.json} (expected values from the osrs-dps-calc
 * reference calculator; each file records the calculator commit), turned into our inputs.
 */
@Value
final class GoldenCase
{
	private static final Map<String, Skill> SKILLS = ImmutableMap.<String, Skill>builder()
		.put("atk", Skill.ATTACK).put("str", Skill.STRENGTH).put("def", Skill.DEFENCE).put("ranged", Skill.RANGED)
		.put("magic", Skill.MAGIC).put("hp", Skill.HITPOINTS).put("prayer", Skill.PRAYER).build();

	String name;
	Loadout loadout;
	PlayerProfile profile;
	Monster monster;
	CombatAssumptions assumptions;
	Expected expected;

	@Value
	static class Expected
	{
		int maxHit;
		double accuracy;
		double dps;
		int attackSpeed;
		int attackRoll;
		int defenceRoll;
	}

	static List<GoldenCase> load(String resource)
	{
		JsonObject doc;
		try (Reader r = new InputStreamReader(GoldenCase.class.getResourceAsStream(resource), StandardCharsets.UTF_8))
		{
			doc = TestGameData.gson().fromJson(r, JsonObject.class);
		}
		catch (Exception e)
		{
			throw new IllegalStateException("cannot read " + resource, e);
		}
		List<GoldenCase> cases = new ArrayList<>();
		for (JsonElement e : doc.getAsJsonArray("cases"))
		{
			cases.add(of(e.getAsJsonObject(), TestGameData.get()));
		}
		return cases;
	}

	private static GoldenCase of(JsonObject c, GameData data)
	{
		String name = c.get("name").getAsString();
		PlayerProfile.PlayerProfileBuilder profile = PlayerProfile.builder();
		for (Map.Entry<String, JsonElement> e : c.getAsJsonObject("skills").entrySet())
		{
			profile.level(SKILLS.get(e.getKey()), e.getValue().getAsInt());
		}

		Map<EquipmentSlot, EquipmentItem> items = new EnumMap<>(EquipmentSlot.class);
		for (Map.Entry<String, JsonElement> e : c.getAsJsonObject("equipment").entrySet())
		{
			EquipmentItem item = data.item(e.getValue().getAsInt())
				.orElseThrow(() -> new IllegalStateException(name + ": no item " + e.getValue()));
			items.put(EquipmentSlot.valueOf(e.getKey().toUpperCase(Locale.ROOT)), item);
		}
		String categoryKey = Optional.ofNullable(items.get(EquipmentSlot.WEAPON))
			.flatMap(EquipmentItem::getWeaponCategory).orElse("UNARMED");
		WeaponCategory category = data.weaponCategory(categoryKey).orElseThrow(IllegalStateException::new);
		Optional<Stance> stance = c.has("styleStance")
			? Optional.of(Stance.valueOf(c.get("styleStance").getAsString().toUpperCase(Locale.ROOT).replace(' ', '_')))
			: Optional.empty();
		String styleName = c.get("style").getAsString();
		WeaponStyle style = category.getStyles().stream()
			.filter(s -> s.getName().equals(styleName) && (!stance.isPresent() || s.getStance() == stance.get()))
			.findFirst().orElseThrow(() -> new IllegalStateException(name + ": no style " + styleName));
		Optional<Spell> spell = c.has("spell")
			? Optional.of(data.spell(c.get("spell").getAsString()).orElseThrow(IllegalStateException::new))
			: Optional.empty();

		List<Potion> potions = new ArrayList<>();
		if (c.has("potions"))
		{
			c.getAsJsonArray("potions").forEach(p -> potions.add(Potion.valueOf(p.getAsString())));
		}
		List<Prayer> prayers = new ArrayList<>();
		if (c.has("prayers"))
		{
			c.getAsJsonArray("prayers").forEach(p -> prayers.add(Prayer.valueOf(p.getAsString())));
		}
		Monster monster = data.monster(c.get("monster").getAsString()).orElseThrow(IllegalStateException::new);

		JsonObject x = c.getAsJsonObject("expected");
		Expected expected = new Expected(x.get("maxHit").getAsInt(), x.get("accuracy").getAsDouble(),
			x.get("dps").getAsDouble(), x.get("attackSpeed").getAsInt(), x.get("attackRoll").getAsInt(),
			x.get("defenceRoll").getAsInt());
		CombatAssumptions assumptions = CombatAssumptions.of(potions, prayers);
		if (c.has("buffs"))
		{
			JsonObject buffs = c.getAsJsonObject("buffs");
			assumptions = assumptions.withOnSlayerTask(buffs.get("onSlayerTask").getAsBoolean())
				.withInWilderness(buffs.get("inWilderness").getAsBoolean());
		}
		return new GoldenCase(name, Loadout.of(items, style, spell), profile.build(), monster, assumptions, expected);
	}

	@Override
	public String toString()
	{
		return name;
	}
}
