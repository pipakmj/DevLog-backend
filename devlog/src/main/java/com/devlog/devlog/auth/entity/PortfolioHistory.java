package com.devlog.devlog.auth.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// A separate mapping keeps history out of ordinary portfolio loads and public responses.
// The row is created and deleted exclusively through PortfolioEntity.
@Entity
@Table(name = "portfolios")
public class PortfolioHistory {
    @Id
    private Long id;

    @JsonIgnore
    @Getter @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "version_history", columnDefinition = "JSON")
    private String versions;
}
