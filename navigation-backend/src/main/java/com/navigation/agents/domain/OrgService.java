package com.navigation.agents.domain;

import com.navigation.common.domain.AuditableEntity;
import com.navigation.sites.domain.Site;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** An organizational unit / service an agent is attached to (SPEC §5, §12). */
@Entity
@Table(name = "services")
@Getter
@Setter
public class OrgService extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 32)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  /** Physical site this service belongs to; nullable until a site is assigned (Phase 4). */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "site_id")
  private Site site;
}
