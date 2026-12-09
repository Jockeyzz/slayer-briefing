package com.slayercompanion.advice;

import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;

/**
 * Writes the advice for mid-main, maxed-main and mid-ironman over every holdable task to {@code build/reports/advice/}, for
 * reading by hand.
 */
public class AdviceReportTest
{
	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	@Test
	public void writesReports() throws IOException
	{
		write(Archetypes.midMain(), AdviceOptions.DEFAULTS, "mid-main.txt");
		write(Archetypes.maxedMain(), AdviceOptions.builder().cannon(true).bursting(true).build(), "maxed-main.txt");
		write(Archetypes.midIronman(), AdviceOptions.builder().ironman(true).build(), "mid-ironman.txt");
	}

	private void write(Archetype a, AdviceOptions options, String file) throws IOException
	{
		StringBuilder sb = new StringBuilder("# ").append(a.getName()).append(" — ").append(options).append("\n\n");
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
		{
			sb.append(AdviceText.render(service.build(AdviceFixtures.assigned(def), a.getProfile(), a.getItems(),
				options))).append('\n');
		}
		Path dir = Paths.get("build", "reports", "advice");
		Files.createDirectories(dir);
		Files.write(dir.resolve(file), sb.toString().getBytes(StandardCharsets.UTF_8));
	}
}
