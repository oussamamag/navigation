package com.navigation.sites.web;

import java.util.UUID;

/** A site row, with the number of organizational services currently attached to it. */
public record SiteResponse(
    UUID id,
    String code,
    String name,
    String icaoCode,
    String city,
    String country,
    String timezone,
    boolean active,
    Double latitude,
    Double longitude,
    long servicesCount) {}
