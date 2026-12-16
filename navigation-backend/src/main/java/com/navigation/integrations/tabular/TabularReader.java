package com.navigation.integrations.tabular;

/** Parses one tabular format into the shared {@link TabularData} shape. */
public interface TabularReader {

  TabularFormat format();

  /** Structurally malformed input is a {@link com.navigation.common.exception.BadRequestException}. */
  TabularData read(byte[] content);
}
