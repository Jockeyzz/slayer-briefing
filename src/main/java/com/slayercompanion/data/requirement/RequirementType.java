package com.slayercompanion.data.requirement;

/**
 * Discriminator of {@link Requirement}; the JSON {@code type} values are the lower-camel forms.
 */
public enum RequirementType
{
	SKILL("skill"),
	QUEST("quest"),
	DIARY("diary"),
	ITEM("item"),
	UNLOCK("unlock"),
	SLAYER_UNLOCK("slayerUnlock"),
	SPELLBOOK("spellbook"),
	COMBAT("combat"),
	MEMBERS("members"),
	ANY_OF("anyOf"),
	RUNES("runes"),
	ASSUMPTION("assumption"),
	UNKNOWN("unknown");

	private final String jsonName;

	RequirementType(String jsonName)
	{
		this.jsonName = jsonName;
	}

	public String jsonName()
	{
		return jsonName;
	}

	/**
	 * @return the type for a JSON {@code type} value, or null if there is none
	 */
	public static RequirementType fromJson(String name)
	{
		for (RequirementType type : values())
		{
			if (type.jsonName.equals(name))
			{
				return type;
			}
		}
		return null;
	}
}
