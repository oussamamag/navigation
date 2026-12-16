package com.navigation.security.ldap;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * LDAP group → Navigation role mapping (SPEC §3.2). Verifies case-insensitive matching, that unmapped
 * groups are ignored, that role codes are normalised to upper-case, and the default-role fallback.
 */
class LdapRoleMapperTest {

  private LdapProperties props;
  private LdapRoleMapper mapper;

  @BeforeEach
  void setUp() {
    props = new LdapProperties();
    Map<String, String> mappings = new LinkedHashMap<>();
    mappings.put("navigation-admins", "ADMIN");
    mappings.put("Controllers", "atc"); // mixed case on both sides
    props.setGroupRoleMappings(mappings);
    props.setDefaultRole("CONSULTATION");
    mapper = new LdapRoleMapper(props);
  }

  @Test
  void mapsKnownGroupsCaseInsensitivelyAndNormalisesRoleCode() {
    Set<String> roles = mapper.rolesFor(Set.of("Navigation-ADMINS", "controllers"));
    assertThat(roles).containsExactlyInAnyOrder("ADMIN", "ATC");
  }

  @Test
  void ignoresUnmappedGroupsButKeepsMappedOnes() {
    Set<String> roles = mapper.rolesFor(Set.of("navigation-admins", "some-other-group"));
    assertThat(roles).containsExactly("ADMIN");
  }

  @Test
  void fallsBackToDefaultRoleWhenNothingMaps() {
    Set<String> roles = mapper.rolesFor(Set.of("unknown-a", "unknown-b"));
    assertThat(roles).containsExactly("CONSULTATION");
  }

  @Test
  void noDefaultRoleYieldsEmptyWhenNothingMaps() {
    props.setDefaultRole("  ");
    assertThat(mapper.rolesFor(Set.of("unknown"))).isEmpty();
  }

  @Test
  void nullGroupsYieldsDefaultRoleOnly() {
    assertThat(mapper.rolesFor(null)).containsExactly("CONSULTATION");
  }
}
