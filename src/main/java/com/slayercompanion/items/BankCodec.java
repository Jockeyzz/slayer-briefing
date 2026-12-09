package com.slayercompanion.items;

import com.google.common.collect.ImmutableMap;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Text encoding of a {@link BankSnapshot} for one config value.
 *
 * <p>Version 1: {@code 1;<capturedAt epoch millis>;<id>[:<qty>],...} with ids ascending and the quantity left out
 * when it is 1 (most of a bank is unstackable gear). Plain text so a user can read it in the config file; a
 * version prefix so the format can change without misreading old values.</p>
 */
public final class BankCodec
{
	static final String VERSION = "1";

	private BankCodec()
	{
	}

	public static String encode(BankSnapshot bank)
	{
		StringBuilder sb = new StringBuilder(bank.getItems().size() * 7 + 24);
		sb.append(VERSION).append(';').append(bank.getCapturedAt().toEpochMilli()).append(';');
		boolean first = true;
		for (Map.Entry<Integer, Integer> e : new TreeMap<>(bank.getItems()).entrySet())
		{
			if (!first)
			{
				sb.append(',');
			}
			first = false;
			sb.append(e.getKey().intValue());
			if (e.getValue() != 1)
			{
				sb.append(':').append(e.getValue().intValue());
			}
		}
		return sb.toString();
	}

	/** Empty for a missing, malformed or other-version value; the caller then treats the bank as never seen. */
	public static Optional<BankSnapshot> decode(String value)
	{
		if (value == null)
		{
			return Optional.empty();
		}
		String[] parts = value.split(";", -1);
		if (parts.length != 3 || !VERSION.equals(parts[0]))
		{
			return Optional.empty();
		}
		try
		{
			Instant capturedAt = Instant.ofEpochMilli(Long.parseLong(parts[1]));
			ImmutableMap.Builder<Integer, Integer> items = ImmutableMap.builder();
			if (!parts[2].isEmpty())
			{
				for (String entry : parts[2].split(","))
				{
					int colon = entry.indexOf(':');
					int id = Integer.parseInt(colon < 0 ? entry : entry.substring(0, colon));
					int qty = colon < 0 ? 1 : Integer.parseInt(entry.substring(colon + 1));
					if (id < 0 || qty <= 0)
					{
						return Optional.empty();
					}
					items.put(id, qty);
				}
			}
			return Optional.of(new BankSnapshot(capturedAt, items.build()));
		}
		catch (IllegalArgumentException e)
		{
			// NumberFormatException, or a duplicate id from ImmutableMap.Builder#build.
			return Optional.empty();
		}
	}
}
