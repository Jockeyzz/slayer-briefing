package com.slayercompanion.advice;

import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * Fresh-eyes audit input: a seeded sample of 20 holdable tasks (10 low-level or boss tasks and 10
 * others), each with the facts the advice shows and the advice for mid-main and mid-ironman,
 * written to {@code build/reports/audit/}. Independent reviewers compare each file with the wiki.
 */
public class AuditDumpTest
{
	/** Fixed seed so the dump is the same on every run. */
	static final long SEED = 17;
	private static final Set<SlayerMaster> LOW_LEVEL = EnumSet.of(SlayerMaster.TURAEL, SlayerMaster.SPRIA,
		SlayerMaster.MAZCHNA);

	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	static List<SlayerTaskDef> sample(GameData data)
	{
		List<SlayerTaskDef> curated = new ArrayList<>();
		List<SlayerTaskDef> others = new ArrayList<>();
		for (SlayerTaskDef t : AdviceFixtures.holdableTasks(data))
		{
			boolean lowOrBoss = t.getKey().getBossSublistId().isPresent()
				|| t.getMasters().stream().anyMatch(m -> LOW_LEVEL.contains(m.getMaster()));
			(lowOrBoss ? curated : others).add(t);
		}
		Random random = new Random(SEED);
		Collections.shuffle(curated, random);
		Collections.shuffle(others, random);
		List<SlayerTaskDef> out = new ArrayList<>(curated.subList(0, 10));
		out.addAll(others.subList(0, 10));
		return out;
	}

	@Test
	public void writesAuditSample() throws IOException
	{
		Path dir = Paths.get("build", "reports", "audit");
		Files.createDirectories(dir);
		StringBuilder index = new StringBuilder();
		int n = 0;
		for (SlayerTaskDef t : sample(data))
		{
			n++;
			String file = String.format("%02d.txt", n);
			index.append(file).append("  ").append(t.getName()).append(" ").append(t.getKey()).append('\n');
			Files.write(dir.resolve(file), dump(t).getBytes(StandardCharsets.UTF_8));
		}
		Files.write(dir.resolve("index.txt"), index.toString().getBytes(StandardCharsets.UTF_8));
	}

	private String dump(SlayerTaskDef t)
	{
		StringBuilder sb = new StringBuilder();
		sb.append("TASK ").append(t.getName()).append(" ").append(t.getKey()).append(" boss=").append(t.isBoss())
			.append(" slayerLevel=").append(t.getSlayerLevel()).append("\n  source ").append(t.getSource()).append('\n');
		sb.append("  masters ").append(t.getMasters().stream().map(m -> m.getMaster().name())
			.collect(Collectors.joining(", "))).append('\n');
		sb.append("  other requirements ").append(t.getOtherRequirements()).append('\n');
		sb.append("  representative ").append(t.getRepresentativeKey().orElse("-")).append('\n');
		sb.append("\nMONSTERS (bundled versions counted for the task)\n");
		for (Monster m : data.monstersFor(t))
		{
			sb.append("  ").append(m.getKey()).append(" '").append(m.getName()).append("'")
				.append(m.getVersion().map(v -> " (" + v + ")").orElse("")).append(" combat ").append(m.getCombatLevel())
				.append("\n    attack styles (wiki) ").append(m.getAttackStylesRaw())
				.append("\n    poison ").append(m.getPoison()).append(" raw=").append(m.getPoisonRaw().orElse("-"))
				.append("\n    max hit ").append(m.getMaxHitRaw())
				.append("\n    elemental weakness ").append(m.getWeakness().map(w -> w.getElement() + " " + w.getPercent()
				+ "%").orElse("none"))
				.append("\n    defence ").append(m.getDefence())
				.append(" defence level ").append(m.getSkills().getDefence()).append(" magic level ")
				.append(m.getSkills().getMagic())
				.append("\n    slayer level ").append(m.getSlayerLevel()).append(" attributes ").append(m.getAttributes())
				.append("\n    source ").append(m.getSource()).append('\n');
		}
		sb.append("\nTASK ITEMS (mandatory/recommended)\n");
		data.taskInfo(t.getKey()).ifPresent(info ->
		{
			for (TaskItem i : info.getItems())
			{
				sb.append("  ").append(i).append('\n');
			}
			info.getNotes().forEach(note -> sb.append("  note ").append(note).append('\n'));
			sb.append("  source ").append(info.getSource()).append('\n');
		});
		sb.append("\nLOCATIONS\n");
		for (Location l : data.locations(t.getKey()))
		{
			sb.append("  ").append(l.getName()).append(" wilderness=").append(l.isWilderness()).append(" konarArea=")
				.append(l.getKonarAreaId()).append(" multi=").append(l.getMultiCombat()).append(" cannon=")
				.append(l.getCannon()).append(" safespot=").append(l.getSafespot()).append(" spawns=")
				.append(l.getSpawnCount()).append("\n    monsters ").append(l.getMonsterKeys())
				.append("\n    requirements ").append(l.getRequirements())
				.append("\n    routes ").append(l.getTravel().stream().map(r -> r.getMethodId() + " (~"
					+ Math.round(r.getWalkSeconds()) + "s walk)").collect(Collectors.joining("; ")))
				.append("\n    source ").append(l.getSource()).append(l.getRoutesSource().map(s -> " routes: " + s)
				.orElse("")).append('\n');
		}
		sb.append("\nADVICE mid-main\n").append(AdviceText.render(service.build(AdviceFixtures.assigned(t),
			Archetypes.midMain().getProfile(), Archetypes.midMain().getItems(), AdviceOptions.DEFAULTS)));
		AdviceOptions iron = AdviceOptions.builder().ironman(true).build();
		sb.append("\nADVICE mid-ironman\n").append(AdviceText.render(service.build(AdviceFixtures.assigned(t),
			Archetypes.midIronman().getProfile(), Archetypes.midIronman().getItems(), iron)));
		return sb.toString();
	}
}
