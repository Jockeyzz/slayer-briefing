package com.slayercompanion.ui.panel;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

public final class PanelTestSupport
{
	private PanelTestSupport()
	{
	}

	static <T> T onEdt(Supplier<T> work) throws Exception
	{
		AtomicReference<T> out = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> out.set(work.get()));
		return out.get();
	}

	static void onEdt(Runnable work) throws Exception
	{
		SwingUtilities.invokeAndWait(work);
	}

	/** Text of every visible label, in tree order; wrapped lines are joined back with spaces per component. */
	public static String text(Component root)
	{
		List<String> out = new ArrayList<>();
		collect(root, out);
		return String.join("\n", out);
	}

	private static void collect(Component c, List<String> out)
	{
		if (!c.isVisible())
		{
			return;
		}
		if (c instanceof JLabel)
		{
			String t = ((JLabel) c).getText();
			if (t != null && !t.isEmpty())
			{
				out.add(t);
			}
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				collect(child, out);
			}
		}
	}
}
