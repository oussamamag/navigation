package com.navigation.identity.web;

import java.util.List;

public record RoleResponse(
    String code,
    String name,
    List<String> permissions) {}
