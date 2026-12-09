package com.slayercompanion.ui.overlay;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Sets;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.ui.overlay.OverlayLine.Icon;
import com.slayercompanion.ui.overlay.OverlayLine.Kind;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.AlternateSprites;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.ImageUtil;

/**
 * The small in-game overlay for the current task (docs/DESIGN.md). Content is set from outside with
 * {@link #setAdvice} / {@link #setVisibleLines} (any thread); {@link #render} only draws the prepared lines.
 * Hidden while there is no advice (logged out, no task, data not loaded).
 */
@Singleton
public class TaskOverlay extends OverlayPanel
{
	static final int WIDTH = 180;

	/** Every switchable line; TASK and NOTE lines are always shown. */
	public static final Set<Kind> ALL_LINES = Sets.immutableEnumSet(Kind.LOCATION, Kind.ROUTE, Kind.ATTACKS,
		Kind.WEAKNESS, Kind.WEAPON);

	/** Height the style and element icons are scaled to: the poison hearts' height, so lines keep one height. */
	static final int ICON_HEIGHT = 14;

	private final Map<Icon, BufferedImage> icons = new EnumMap<>(Icon.class);

	private TaskAdvice advice;
	private Set<Kind> visible = ALL_LINES;
	/** What render() draws; replaced whole, never mutated after publication. */
	private volatile ImmutableList<OverlayLineComponent> components;

	@Inject
	public TaskOverlay(SkillIconManager skillIcons)
	{
		setPosition(OverlayPosition.TOP_LEFT);
		setPriority(PRIORITY_LOW);
		panelComponent.setPreferredSize(new Dimension(WIDTH, 0));
		panelComponent.setGap(new Point(0, 1));
		// Bundled in the client jar, so they need neither the game cache nor the client thread.
		icons.put(Icon.POISON, ImageUtil.loadImageResource(AlternateSprites.class, AlternateSprites.POISON_HEART));
		icons.put(Icon.VENOM, ImageUtil.loadImageResource(AlternateSprites.class, AlternateSprites.VENOM_HEART));
		icons.put(Icon.DISEASE, ImageUtil.loadImageResource(AlternateSprites.class, AlternateSprites.DISEASE_HEART));
		BufferedImage attack = fit(skillIcons.getSkillImage(Skill.ATTACK, true));
		icons.put(Icon.MELEE, attack);
		// Until the game's stab/slash/crush icons have loaded (and in snapshots, which have no cache).
		icons.put(Icon.STAB, attack);
		icons.put(Icon.SLASH, attack);
		icons.put(Icon.CRUSH, attack);
		icons.put(Icon.RANGED, fit(skillIcons.getSkillImage(Skill.RANGED, true)));
		icons.put(Icon.MAGIC, fit(skillIcons.getSkillImage(Skill.MAGIC, true)));
	}

	/**
	 * Requests the icons that come from the game cache, so they arrive later: the combat options tab's stab, slash
	 * and crush icons (a stab sword's Stab, a slash sword's Slash, a mace's Pound) and the rune pictures for
	 * elemental weaknesses. Until then stab/slash/crush show the Attack icon and a weakness has no icon.
	 */
	public void loadGameIcons(ItemManager itemManager, SpriteManager spriteManager)
	{
		loadSprite(spriteManager, Icon.STAB, SpriteID.Combaticons.SWORD_STAB);
		loadSprite(spriteManager, Icon.SLASH, SpriteID.Combaticons.SWORD_SLASH);
		loadSprite(spriteManager, Icon.CRUSH, SpriteID.Combaticons.MACE_POUND);
		loadItemIcon(itemManager, Icon.FIRE, ItemID.FIRERUNE);
		loadItemIcon(itemManager, Icon.WATER, ItemID.WATERRUNE);
		loadItemIcon(itemManager, Icon.EARTH, ItemID.EARTHRUNE);
		loadItemIcon(itemManager, Icon.AIR, ItemID.AIRRUNE);
	}

	private void loadSprite(SpriteManager spriteManager, Icon icon, int spriteId)
	{
		spriteManager.getSpriteAsync(spriteId, 0, image -> setIcon(icon, fit(image)));
	}

	private void loadItemIcon(ItemManager itemManager, Icon icon, int itemId)
	{
		AsyncBufferedImage image = itemManager.getImage(itemId);
		image.onLoaded(() -> setIcon(icon, fit(image)));
	}

	/** Sets the picture for an icon (scaled to the line height) and redraws the lines that use it. */
	public synchronized void setIcon(Icon icon, BufferedImage image)
	{
		icons.put(icon, image);
		rebuild();
	}

	/** Trims transparent borders (item pictures have wide ones) and scales to {@link #ICON_HEIGHT}. */
	static BufferedImage fit(BufferedImage image)
	{
		int minX = image.getWidth();
		int minY = image.getHeight();
		int maxX = -1;
		int maxY = -1;
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				if ((image.getRGB(x, y) >>> 24) != 0)
				{
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x);
					maxY = Math.max(maxY, y);
				}
			}
		}
		if (maxX < 0)
		{
			return image;
		}
		BufferedImage trimmed = image.getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
		int h = Math.min(ICON_HEIGHT, trimmed.getHeight());
		int w = Math.max(1, Math.round((float) trimmed.getWidth() * h / trimmed.getHeight()));
		return ImageUtil.resizeImage(trimmed, w, h, true);
	}

	/** New advice, or null to hide the overlay. */
	public synchronized void setAdvice(@Nullable TaskAdvice advice)
	{
		this.advice = advice;
		rebuild();
	}

	public synchronized void setVisibleLines(Set<Kind> visible)
	{
		this.visible = visible.isEmpty() ? EnumSet.noneOf(Kind.class) : EnumSet.copyOf(visible);
		rebuild();
	}

	/** The lines currently shown, for tests and the panel's consistency checks. */
	public Optional<ImmutableList<OverlayLine>> lines()
	{
		ImmutableList<OverlayLineComponent> c = components;
		return c == null ? Optional.empty()
			: Optional.of(c.stream().map(OverlayLineComponent::getLine).collect(ImmutableList.toImmutableList()));
	}

	ImmutableList<OverlayLineComponent> components()
	{
		return components;
	}

	private void rebuild()
	{
		if (advice == null)
		{
			components = null;
			return;
		}
		Map<Icon, BufferedImage> snapshot = Collections.unmodifiableMap(new EnumMap<>(icons));
		ImmutableList.Builder<OverlayLineComponent> out = ImmutableList.builder();
		for (OverlayLine line : OverlayModel.lines(advice, visible))
		{
			out.add(new OverlayLineComponent(line, snapshot));
		}
		components = out.build();
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		ImmutableList<OverlayLineComponent> lines = components;
		if (lines == null)
		{
			return null;
		}
		// The small font keeps six lines compact, as core's XP info boxes do.
		graphics.setFont(FontManager.getRunescapeSmallFont());
		panelComponent.getChildren().addAll(lines);
		return super.render(graphics);
	}
}
