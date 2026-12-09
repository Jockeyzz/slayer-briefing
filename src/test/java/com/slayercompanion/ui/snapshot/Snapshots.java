package com.slayercompanion.ui.snapshot;

import com.slayercompanion.ui.overlay.OverlaySnapshots;
import com.slayercompanion.ui.panel.PanelSnapshots;

/** Entry point of {@code ./gradlew snapshots}: overlay and panel. */
public final class Snapshots
{
	private Snapshots()
	{
	}

	public static void main(String[] args) throws Exception
	{
		OverlaySnapshots.main(args);
		PanelSnapshots.main(args);
	}
}
