package com.slayercompanion.data;

import com.google.gson.Gson;

/**
 * The real bundled data, loaded once per test JVM.
 */
public final class TestGameData
{
	private TestGameData()
	{
	}

	// The plugin uses RuneLite's injected Gson; tests have no injector, and a default Gson parses the same JSON.
	public static Gson gson()
	{
		return new Gson();
	}

	public static GameData get()
	{
		return Holder.DATA;
	}

	private static final class Holder
	{
		private static final GameData DATA = new GameDataLoader(gson()).load();
	}
}
