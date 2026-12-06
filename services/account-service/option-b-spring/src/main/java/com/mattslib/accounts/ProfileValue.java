package com.mattslib.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

/**
 * One app-specific detail of one user, e.g. (user, demo-app, phone, "+44...").
 *
 * <p>Stored as rows rather than columns so a new app or field needs no database change.
 */
@Entity
@Table(name = "profile_value",
        uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "appId", "fieldKey"}))
public class ProfileValue {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false)
    private UUID accountId;

    @Column(nullable = false, length = 80)
    private String appId;

    @Column(nullable = false, length = 80)
    private String fieldKey;

    @Column(name = "field_value", nullable = false, length = 200)
    private String value;

    protected ProfileValue() {}

    public ProfileValue(UUID accountId, String appId, String fieldKey, String value) {
        this.accountId = accountId;
        this.appId = appId;
        this.fieldKey = fieldKey;
        this.value = value;
    }

    public String getAppId() { return appId; }
    public String getFieldKey() { return fieldKey; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
}
