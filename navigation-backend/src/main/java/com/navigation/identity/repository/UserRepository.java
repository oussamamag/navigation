package com.navigation.identity.repository;

import com.navigation.identity.domain.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

  Optional<User> findByUsername(String username);

  boolean existsByUsername(String username);

  /** Logins of every user holding the given role code — used to expand ROLE distribution targets. */
  @Query("select u.username from User u join u.roles r where r.code = :roleCode")
  List<String> findUsernamesByRoleCode(@Param("roleCode") String roleCode);
}
