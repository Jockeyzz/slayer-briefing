package com.slayercompanion.data;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Function;

/**
 * A value that the data sources either state or leave unknown. Unlike {@link java.util.Optional}, "unknown" here
 * is not "absent": an unknown requirement list may still contain requirements nobody could confirm.
 */
public final class Known<T>
{
	private static final Known<?> UNKNOWN = new Known<>(null);

	private final T value;

	private Known(T value)
	{
		this.value = value;
	}

	public static <T> Known<T> of(T value)
	{
		return new Known<>(Objects.requireNonNull(value, "value"));
	}

	@SuppressWarnings("unchecked")
	public static <T> Known<T> unknown()
	{
		return (Known<T>) UNKNOWN;
	}

	public boolean isKnown()
	{
		return value != null;
	}

	/**
	 * @throws NoSuchElementException if the value is unknown
	 */
	public T get()
	{
		if (value == null)
		{
			throw new NoSuchElementException("value is unknown");
		}
		return value;
	}

	public T orElse(T other)
	{
		return value != null ? value : other;
	}

	public <R> Known<R> map(Function<? super T, ? extends R> mapper)
	{
		return value != null ? Known.of(mapper.apply(value)) : unknown();
	}

	@Override
	public boolean equals(Object o)
	{
		return o instanceof Known && Objects.equals(value, ((Known<?>) o).value);
	}

	@Override
	public int hashCode()
	{
		return Objects.hashCode(value);
	}

	@Override
	public String toString()
	{
		return value != null ? "Known[" + value + "]" : "Known[unknown]";
	}
}
