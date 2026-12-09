package com.slayercompanion.items;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableMap;
import com.slayercompanion.fixtures.Archetypes;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.Test;

public class BankCodecTest
{
	private static final Instant T = Instant.parse("2026-12-08T12:34:56.789Z");

	@Test
	public void roundTripsSmallBank()
	{
		BankSnapshot bank = new BankSnapshot(T, ImmutableMap.of(4151, 1, 379, 250, 995, Integer.MAX_VALUE));
		String encoded = BankCodec.encode(bank);
		assertEquals("1;" + T.toEpochMilli() + ";379:250,995:2147483647,4151", encoded);
		assertEquals(Optional.of(bank), BankCodec.decode(encoded));
	}

	@Test
	public void roundTripsEmptyBank()
	{
		BankSnapshot bank = new BankSnapshot(T, ImmutableMap.of());
		assertEquals(Optional.of(bank), BankCodec.decode(BankCodec.encode(bank)));
	}

	@Test
	public void rejectsMalformedOrOtherVersions()
	{
		for (String bad : new String[]{null, "", "1", "1;x;4151", "2;0;4151", "1;0;4151:0", "1;0;-5", "1;0;4151,4151",
			"1;0;4151:", "1;0;a:b", "1;0;4151;extra"})
		{
			assertEquals(bad, Optional.empty(), BankCodec.decode(bad));
		}
	}

	/**
	 * A large bank (2,000 distinct ids with quantities) round-trips; size and time are printed.
	 */
	@Test
	public void largeBankRoundTripsQuickly()
	{
		Random random = new Random(7);
		ImmutableMap.Builder<Integer, Integer> items = ImmutableMap.builder();
		Set<Integer> used = new HashSet<>();
		while (used.size() < 2000)
		{
			int id = random.nextInt(32000);
			if (used.add(id))
			{
				// About half unstackable gear (quantity 1), the rest stacks of varying size.
				items.put(id, random.nextBoolean() ? 1 : 1 + random.nextInt(random.nextBoolean() ? 1000 : 50_000_000));
			}
		}
		BankSnapshot bank = new BankSnapshot(T, items.build());

		// Warm up, then time encode + decode.
		for (int i = 0; i < 20; i++)
		{
			BankCodec.decode(BankCodec.encode(bank));
		}
		long start = System.nanoTime();
		String encoded = BankCodec.encode(bank);
		Optional<BankSnapshot> decoded = BankCodec.decode(encoded);
		double ms = (System.nanoTime() - start) / 1e6;

		assertEquals(Optional.of(bank), decoded);
		System.out.printf("BankCodec: 2000 ids -> %d chars, encode+decode %.2f ms%n", encoded.length(), ms);
		assertTrue("encoded size " + encoded.length(), encoded.length() < 24_000);
		assertTrue("took " + ms + " ms", ms < 50);
	}

	@Test
	public void maxedMainBankSize()
	{
		OwnedItems owned = Archetypes.maxedMain().getItems();
		BankSnapshot bank = new BankSnapshot(T, owned.contents(ItemStorage.BANK));
		String encoded = BankCodec.encode(bank);
		System.out.printf("BankCodec: maxed-main bank %d ids -> %d chars%n", bank.getItems().size(), encoded.length());
		assertEquals(Optional.of(bank), BankCodec.decode(encoded));
	}
}
