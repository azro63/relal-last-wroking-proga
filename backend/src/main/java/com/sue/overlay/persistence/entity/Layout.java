package com.sue.overlay.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "layouts")
@Getter
@Setter
public class Layout extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String name;

    /** JSON раскладки: { canvas, widgets: [...] }. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String json;

    /** Активная раскладка, которую показывает /overlay.html. */
    @Column(nullable = false)
    private boolean active;
}
