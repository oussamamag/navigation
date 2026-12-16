package com.navigation.audit.service;

/**
 * One field that changed value during an update, captured by a service before/after a mutation
 * (SPEC §9.4). {@code field} is the DTO/domain field name (not the DB column); {@code oldValue}
 * and {@code newValue} are already stringified so callers never hand over a raw entity reference.
 */
public record FieldChange(String field, String oldValue, String newValue) {}
