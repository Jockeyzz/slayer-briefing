package com.slayercompanion.data;

import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;

/**
 * A slayer master's identity from {@code tasks.json}.
 */
@Value
public class MasterInfo
{
	SlayerMaster master;
	/** {@code SlayerMasterTask.COL_MASTER_ID}, the {@code SLAYER_MASTER} varbit value; empty for Steve and Kuradal. */
	OptionalInt gameId;
	String displayName;
	/** The master whose task list this one uses (Steve: Nieve, Kuradal: Duradel). */
	Optional<SlayerMaster> sharesListOf;
	String source;
}
