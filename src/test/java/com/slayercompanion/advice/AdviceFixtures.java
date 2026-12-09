package com.slayercompanion.advice;

import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.SlayerTaskDef.MasterAssignment;
import com.slayercompanion.task.SlayerTask;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/** Builds the task snapshots the advice tests feed in, as the tracker would for a player holding the task. */
public final class AdviceFixtures
{
	private AdviceFixtures()
	{
	}

	/** Tasks a player can hold (as LocationCoverageTest): assigned by a master, or a boss sub-task. */
	public static List<SlayerTaskDef> holdableTasks(GameData data)
	{
		return data.tasks().stream()
			.filter(t -> !t.getMonsterKeys().isEmpty() && (!t.getMasters().isEmpty() || t.isBoss()))
			.collect(Collectors.toList());
	}

	/**
	 * The task as assigned by a typical master: one that is neither Konar nor Krystilia when possible (their
	 * area/Wilderness rules are tested separately), else Krystilia, else Konar with her first area.
	 */
	public static SlayerTask assigned(SlayerTaskDef def)
	{
		Optional<MasterAssignment> master = def.getMasters().stream()
			.min(Comparator.comparingInt(a -> a.getMaster() == SlayerMaster.KONAR ? 2
				: a.getMaster() == SlayerMaster.KRYSTILIA ? 1 : 0));
		SlayerTask.SlayerTaskBuilder b = SlayerTask.builder().key(def.getKey()).name(def.getName())
			.definition(Optional.of(def)).remaining(100).initialAmount(OptionalInt.of(150))
			.master(master.map(MasterAssignment::getMaster));
		if (master.isPresent() && master.get().getMaster() == SlayerMaster.KONAR
			&& !master.get().getKonarAreaIds().isEmpty())
		{
			b.konarAreaId(OptionalInt.of(master.get().getKonarAreaIds().get(0)));
		}
		return b.build();
	}
}
