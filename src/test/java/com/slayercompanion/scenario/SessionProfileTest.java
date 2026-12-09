package com.slayercompanion.scenario;

import static org.junit.Assert.assertTrue;

import com.slayercompanion.GameSession;
import com.slayercompanion.GameSession.Masters;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataLoader;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.ui.overlay.TaskOverlay;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.runelite.client.game.SkillIconManager;
import org.junit.Test;

/**
 * Performance profile of a player's session: startup (data load), recompute per task change and per kill,
 * overlay render, and the heap the loaded data holds. Writes {@code build/reports/performance/profile.txt} and
 * asserts the budgets of docs/TESTING.md (advice under 500 ms, render under 1 ms). Timings are wall-clock on the
 * build machine, so the budgets are generous upper bounds, not benchmarks.
 */
public class SessionProfileTest
{
	private static final long ADVICE_BUDGET_MS = 500;
	private static final double RENDER_BUDGET_MS = 1.0;

	private final List<String> report = new ArrayList<>();

	@Test
	public void sessionStaysWithinBudgets() throws Exception
	{
		dataLoadAndHeap();
		adviceRecompute();
		liveSession();
		write();
	}

	private void dataLoadAndHeap()
	{
		GameDataLoader loader = new GameDataLoader(TestGameData.gson());
		long before = usedHeap();
		long start = System.nanoTime();
		GameData copy = loader.load();
		long firstMs = (System.nanoTime() - start) / 1_000_000;
		long held = usedHeap() - before;
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 3; i++)
		{
			long s = System.nanoTime();
			loader.load();
			best = Math.min(best, (System.nanoTime() - s) / 1_000_000);
		}
		line("data load: first %d ms in this JVM, best of 3 warm %d ms (runs on the executor, not the client thread)",
			firstMs, best);
		line("heap held by one loaded GameData: ~%.1f MB (%d tasks)", held / 1e6, copy.tasks().size());
	}

	private void adviceRecompute()
	{
		GameData data = TestGameData.get();
		AdviceService service = new AdviceService(data);
		List<SlayerTaskDef> tasks = AdviceFixtures.holdableTasks(data);
		for (Archetype who : Archetypes.all())
		{
			AdviceOptions options = AdviceOptions.builder().ironman(who.getProfile().getAccountType().isIronman())
				.cannon(true).build();
			for (SlayerTaskDef def : tasks.subList(0, 10))
			{
				service.build(AdviceFixtures.assigned(def), who.getProfile(), who.getItems(), options);
			}
			long worst = 0;
			long total = 0;
			String worstTask = "";
			for (SlayerTaskDef def : tasks)
			{
				long s = System.nanoTime();
				service.build(AdviceFixtures.assigned(def), who.getProfile(), who.getItems(), options);
				long ms = (System.nanoTime() - s) / 1_000_000;
				total += ms;
				if (ms > worst)
				{
					worst = ms;
					worstTask = def.getName();
				}
			}
			line("advice (task change), %s, %d tasks: mean %d ms, worst %d ms (%s)", who.getName(), tasks.size(),
				total / tasks.size(), worst, worstTask);
			assertTrue(who.getName() + " worst " + worst + " ms on " + worstTask, worst < ADVICE_BUDGET_MS);
		}
	}

	private void liveSession() throws Exception
	{
		try (GameSession s = new GameSession())
		{
			long start = System.nanoTime();
			s.start();
			long first = (System.nanoTime() - start) / 1_000_000;
			s.stop();
			start = System.nanoTime();
			s.start();
			line("plugin startUp with data already loaded: first %d ms (class loading, Swing set-up), restart %d ms;"
				+ " both include the simulator's 100 ms settle wait",
				first, (System.nanoTime() - start) / 1_000_000);
			s.login(Archetypes.maxedMain(), "profile").openBank();
			String[] tasks = {"Abyssal Demons", "Gargoyles", "Black Dragons", "Kalphites", "Hydras", "Cows"};
			long worstAssign = 0;
			long worstKill = 0;
			for (String task : tasks)
			{
				long a = System.nanoTime();
				s.assign(task, 150, masterFor(task));
				worstAssign = Math.max(worstAssign, (System.nanoTime() - a) / 1_000_000);
				long k = System.nanoTime();
				s.kill(1);
				worstKill = Math.max(worstKill, (System.nanoTime() - k) / 1_000_000);
			}
			line("session (maxed-main, %d task changes): worst task change %d ms, worst kill %d ms, both including"
				+ " the updater's debounce and the panel update on the EDT", tasks.length, worstAssign, worstKill);
			TaskAdvice advice = s.advice().orElseThrow(IllegalStateException::new);
			renderCost(advice);
		}
	}

	private static int masterFor(String task)
	{
		return "Cows".equals(task) ? Masters.TURAEL : Masters.DURADEL;
	}

	private void renderCost(TaskAdvice advice)
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		overlay.setAdvice(advice);
		BufferedImage image = new BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		for (int i = 0; i < 500; i++)
		{
			overlay.render(g);
		}
		int runs = 2000;
		long start = System.nanoTime();
		for (int i = 0; i < runs; i++)
		{
			overlay.render(g);
		}
		double ms = (System.nanoTime() - start) / 1e6 / runs;
		g.dispose();
		line("overlay render: %.3f ms per frame (off-screen)", ms);
		assertTrue("render took " + ms + " ms", ms < RENDER_BUDGET_MS);
	}

	private static long usedHeap()
	{
		Runtime rt = Runtime.getRuntime();
		for (int i = 0; i < 3; i++)
		{
			System.gc();
		}
		return rt.totalMemory() - rt.freeMemory();
	}

	private void line(String format, Object... args)
	{
		String s = String.format(Locale.ROOT, format, args);
		System.out.println(s);
		report.add(s);
	}

	private void write() throws IOException
	{
		Path dir = Paths.get("build", "reports", "performance");
		Files.createDirectories(dir);
		Files.write(dir.resolve("profile.txt"), report, StandardCharsets.UTF_8);
	}
}
