package com.slayercompanion.preview;

import com.slayercompanion.ui.panel.PanelState;
import com.slayercompanion.ui.panel.PanelStates;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * {@code ./gradlew runPreview}: the dev client with only {@link PreviewPlugin}. Pick what it shows with
 * {@code -Pview=<name>} (a snapshot state, default "normal") or {@code -Parchetype=mid-main -Ptask="Abyssal Demons"}.
 */
public final class PreviewLauncher
{
	private PreviewLauncher()
	{
	}

	// loadBuiltin is a generic varargs method; the single-class call is type-safe.
	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(PreviewPlugin.class);
		RuneLite.main(args);
	}

	static PanelState selectedState()
	{
		String task = System.getProperty("preview.task", "");
		if (!task.isEmpty())
		{
			return PanelStates.forTask(System.getProperty("preview.archetype", "mid-main"), task, 100);
		}
		String name = System.getProperty("preview.state", "normal");
		return PanelStates.byName(name).orElseThrow(() -> new IllegalArgumentException("unknown preview state "
			+ name + "; one of: " + PreviewPlugin.states())).getState();
	}
}
