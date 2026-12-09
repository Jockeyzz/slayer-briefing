package com.slayercompanion.combat;

import lombok.Value;

/**
 * One possible outcome of a successful attack: the damage dealt and its probability among the outcomes of the same
 * damage roll (the probabilities of one roll's outcomes add up to that roll's probability).
 */
@Value
public class WeightedHit
{
	double probability;
	int damage;
}
