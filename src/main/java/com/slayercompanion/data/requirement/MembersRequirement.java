package com.slayercompanion.data.requirement;

/**
 * Membership (a members' world).
 */
public final class MembersRequirement implements Requirement
{
	public static final MembersRequirement INSTANCE = new MembersRequirement();

	private MembersRequirement()
	{
	}

	@Override
	public RequirementType getType()
	{
		return RequirementType.MEMBERS;
	}

	@Override
	public String toString()
	{
		return "MembersRequirement";
	}
}
