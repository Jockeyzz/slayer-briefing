package com.slayercompanion.location;

import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.requirement.RequirementContext;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.NonNull;
import lombok.Value;

/**
 * Input of {@link LocationAdvisor#advise}: the task, Konar's assigned area, the assigning master, the player.
 */
@Value
public class LocationRequest
{
	@NonNull
	TaskKey task;
	/** Konar's assigned area (SlayerArea id); pins the location when present. */
	@NonNull
	OptionalInt konarAreaId;
	@NonNull
	Optional<SlayerMaster> master;
	@NonNull
	RequirementContext context;
	@NonNull
	LocationOptions options;
}
