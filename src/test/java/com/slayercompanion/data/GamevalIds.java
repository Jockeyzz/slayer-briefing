package com.slayercompanion.data;

import com.google.common.collect.ImmutableSet;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * All int constants of a RuneLite gameval class. Reflection is used in tests only, never in the plugin.
 */
final class GamevalIds
{
	private GamevalIds()
	{
	}

	static ImmutableSet<Integer> of(Class<?> gamevalClass)
	{
		ImmutableSet.Builder<Integer> ids = ImmutableSet.builder();
		for (Field f : gamevalClass.getFields())
		{
			if (f.getType() == int.class && Modifier.isStatic(f.getModifiers()))
			{
				try
				{
					ids.add(f.getInt(null));
				}
				catch (IllegalAccessException e)
				{
					throw new AssertionError(e);
				}
			}
		}
		return ids.build();
	}
}
