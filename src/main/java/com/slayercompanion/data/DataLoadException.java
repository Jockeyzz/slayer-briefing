package com.slayercompanion.data;

/**
 * A bundled data file is missing, unparsable or breaks its schema. The message names the file and the record.
 */
public class DataLoadException extends RuntimeException
{
	public DataLoadException(String message)
	{
		super(message);
	}

	public DataLoadException(String message, Throwable cause)
	{
		super(message, cause);
	}
}
