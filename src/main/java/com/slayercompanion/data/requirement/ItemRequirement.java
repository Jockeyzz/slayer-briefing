package com.slayercompanion.data.requirement;

import com.google.common.collect.ImmutableList;
import java.util.Optional;
import lombok.Value;

/**
 * Possession of one of several items.
 */
@Value
public class ItemRequirement implements Requirement
{
	/** Any one of these item ids satisfies the requirement. */
	ImmutableList<Integer> itemIds;
	int quantity;
	/** Display name for the item group, e.g. "Slayer ring"; empty when the data gives none. */
	Optional<String> name;

	public ItemRequirement(ImmutableList<Integer> itemIds, int quantity)
	{
		this(itemIds, quantity, Optional.empty());
	}

	public ItemRequirement(ImmutableList<Integer> itemIds, int quantity, Optional<String> name)
	{
		this.itemIds = itemIds;
		this.quantity = quantity;
		this.name = name;
	}

	@Override
	public RequirementType getType()
	{
		return RequirementType.ITEM;
	}
}
