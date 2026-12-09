package com.slayercompanion.ui.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.api.Skill;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

/** Rendering-level checks: hidden without advice, fits its width for every sweep advice, cheap to draw. */
public class TaskOverlayTest
{
	/** Narrowest width checked: RuneLite's standard panel width, in case the player shrinks the overlay. */
	private static final int NARROW = 129;

	private static List<TaskAdvice> sweep;

	@BeforeClass
	public static void buildSweep()
	{
		GameData data = TestGameData.get();
		AdviceService service = new AdviceService(data);
		List<TaskAdvice> out = new ArrayList<>();
		for (Archetype a : Archetypes.all())
		{
			for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
			{
				out.add(service.build(AdviceFixtures.assigned(def), a.getProfile(), a.getItems(), AdviceOptions.DEFAULTS));
			}
		}
		OverlayStates.all().forEach(s -> out.add(s.getAdvice()));
		sweep = ImmutableList.copyOf(out);
	}

	@Test
	public void noAdviceRendersNothingAndDrawsNothing()
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		assertNull(overlay.render(g));
		g.dispose();
		assertTrue(blank(image));
		assertFalse(overlay.lines().isPresent());

		overlay.setAdvice(sweep.get(0));
		assertTrue(overlay.lines().isPresent());
		overlay.setAdvice(null);
		assertFalse(overlay.lines().isPresent());
	}

	@Test
	public void everySweepAdviceFitsInSixLinesAndItsWidth()
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		Font font = FontManager.getRunescapeSmallFont();
		for (TaskAdvice advice : sweep)
		{
			overlay.setAdvice(advice);
			String task = advice.getHeader().getTaskName();
			assertTrue(task, overlay.lines().get().size() <= OverlayModel.MAX_LINES);
			for (int width : new int[]{TaskOverlay.WIDTH, NARROW})
			{
				overlay.setPreferredSize(new Dimension(width, 0));
				Dimension size = renderTwice(overlay);
				assertEquals(task, width, size.width);
				for (OverlayLineComponent c : overlay.components())
				{
					int inner = c.getBounds().width;
					assertTrue(task + ": '" + c.fittedText() + "' needs " + c.drawnWidth() + " > " + inner,
						c.drawnWidth() <= inner);
				}
			}
			for (OverlayLine line : overlay.lines().get())
			{
				String all = line.getLabel() + line.getText() + line.getRight() + "...";
				assertEquals(task + ": glyph missing in '" + all + "'", -1, font.canDisplayUpTo(all));
				String lower = all.toLowerCase(Locale.ROOT);
				assertFalse(task + ": " + all, lower.contains("prayer") || lower.contains("protect from"));
			}
		}
	}

	@Test
	public void bundledStyleIconsAreLoadedAtLineHeight()
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		overlay.setAdvice(OverlayStates.all().get(0).getAdvice());
		renderTwice(overlay);
		OverlayLineComponent attacks = overlay.components().stream()
			.filter(c -> c.getLine().getKind() == OverlayLine.Kind.ATTACKS).findFirst().get();
		assertTrue(attacks.drawsPartIcons());
		BufferedImage melee = TaskOverlay.fit(new SkillIconManager().getSkillImage(Skill.ATTACK, true));
		assertEquals(TaskOverlay.ICON_HEIGHT, melee.getHeight());
	}

	@Test
	@SuppressWarnings("unchecked") // Mockito cannot capture a generic Consumer without an unchecked class literal
	public void stabSlashCrushUseTheGameIconsOnceLoadedAndTheSwordUntilThen()
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		SpriteManager sprites = mock(SpriteManager.class);
		ItemManager items = mock(ItemManager.class);
		when(items.getImage(anyInt())).thenAnswer(i -> new AsyncBufferedImage(mock(ClientThread.class), 36, 32,
			BufferedImage.TYPE_INT_ARGB));
		overlay.loadGameIcons(items, sprites);
		overlay.setAdvice(OverlayStates.all().get(0).getAdvice());
		OverlayLineComponent before = attacks(overlay);
		assertEquals(OverlayLine.Icon.STAB, before.getLine().getParts().get(0).getIcon());
		assertTrue("the Attack sword stands in", before.drawsPartIcons());

		ArgumentCaptor<Consumer<BufferedImage>> stab = ArgumentCaptor.forClass(Consumer.class);
		verify(sprites).getSpriteAsync(eq(SpriteID.Combaticons.SWORD_STAB), eq(0), stab.capture());
		verify(sprites).getSpriteAsync(eq(SpriteID.Combaticons.SWORD_SLASH), eq(0), ArgumentMatchers.<Consumer<BufferedImage>>any());
		verify(sprites).getSpriteAsync(eq(SpriteID.Combaticons.MACE_POUND), eq(0), ArgumentMatchers.<Consumer<BufferedImage>>any());
		BufferedImage icon = new BufferedImage(30, 28, BufferedImage.TYPE_INT_ARGB);
		icon.setRGB(3, 3, 0xFFFF0000);
		icon.setRGB(20, 25, 0xFFFF0000);
		stab.getValue().accept(icon);
		OverlayLineComponent after = attacks(overlay);
		assertTrue(after.drawsPartIcons());
		assertTrue("redrawn with the new icon", after != before);
	}

	private static OverlayLineComponent attacks(TaskOverlay overlay)
	{
		renderTwice(overlay);
		return overlay.components().stream().filter(c -> c.getLine().getKind() == OverlayLine.Kind.ATTACKS)
			.findFirst().get();
	}

	@Test
	public void partsKeepTheirIconsAndDropWordsBeforeShortening()
	{
		Map<OverlayLine.Icon, BufferedImage> icons = new EnumMap<>(OverlayLine.Icon.class);
		for (OverlayLine.Icon icon : OverlayLine.Icon.values())
		{
			icons.put(icon, new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB));
		}
		OverlayLine line = OverlayLine.list(OverlayLine.Kind.ATTACKS, OverlayModel.LABEL_ATTACKS, List.of(
			new OverlayLine.Part(OverlayLine.Icon.MELEE, "Crush"), new OverlayLine.Part(OverlayLine.Icon.MAGIC, "Magic"),
			new OverlayLine.Part(OverlayLine.Icon.RANGED, "Ranged"),
			new OverlayLine.Part(OverlayLine.Icon.NONE, "Dragonfire")), OverlayLine.Tone.PRIMARY)
			.withIcon(OverlayLine.Icon.POISON);

		OverlayLineComponent wide = render(line, icons, 400);
		assertTrue(wide.drawsPartIcons());
		assertEquals("Crush, Magic, Ranged, Dragonfire", wide.fittedText());

		OverlayLineComponent normal = render(line, icons, TaskOverlay.WIDTH);
		assertTrue(normal.drawsPartIcons());
		assertEquals("the icons stay, their words go; the style without an icon keeps its name", "Dragonfire",
			normal.fittedText());
		assertTrue(normal.drawnWidth() <= TaskOverlay.WIDTH);

		OverlayLineComponent tiny = render(line, icons, 90);
		assertFalse(tiny.drawsPartIcons());
		assertTrue(tiny.fittedText(), tiny.fittedText().endsWith("..."));
		assertTrue(tiny.drawnWidth() <= 90);
	}

	@Test
	public void missingIconImagesStillDrawTheText()
	{
		OverlayLine line = OverlayLine.list(OverlayLine.Kind.WEAKNESS, OverlayModel.LABEL_WEAK,
			List.of(new OverlayLine.Part(OverlayLine.Icon.FIRE, "Fire 50%")), OverlayLine.Tone.PRIMARY);
		OverlayLineComponent c = render(line, Map.of(), TaskOverlay.WIDTH);
		assertFalse(c.drawsPartIcons());
		assertEquals("Fire 50%", c.fittedText());
	}

	private static OverlayLineComponent render(OverlayLine line, Map<OverlayLine.Icon, BufferedImage> icons, int width)
	{
		OverlayLineComponent c = new OverlayLineComponent(line, icons);
		BufferedImage image = new BufferedImage(500, 50, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setFont(FontManager.getRunescapeSmallFont());
		c.setPreferredSize(new Dimension(width, 0));
		c.render(g);
		g.dispose();
		return c;
	}

	@Test
	public void longTextIsShortenedWithAnEllipsis()
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		overlay.setAdvice(OverlayStates.all().stream().filter(s -> s.getName().equals("long-names")).findFirst()
			.get().getAdvice());
		renderTwice(overlay);
		OverlayLineComponent location = overlay.components().get(1);
		assertTrue(location.fittedText(), location.fittedText().endsWith("..."));
		assertTrue(location.getLine().getText().startsWith(location.fittedText().replace("...", "")));
	}

	@Test
	public void renderStaysWithinItsTimeBudget()
	{
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		overlay.setAdvice(sweep.get(sweep.size() - 1));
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
		double millis = (System.nanoTime() - start) / 1e6 / runs;
		g.dispose();
		// docs/TESTING.md budget: under 1 ms per render.
		assertTrue("render took " + millis + " ms", millis < 1.0);
	}

	private static Dimension renderTwice(TaskOverlay overlay)
	{
		BufferedImage image = new BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		overlay.render(g);
		Dimension size = overlay.render(g);
		g.dispose();
		return size;
	}

	private static boolean blank(BufferedImage image)
	{
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				if (image.getRGB(x, y) != 0)
				{
					return false;
				}
			}
		}
		return true;
	}
}
