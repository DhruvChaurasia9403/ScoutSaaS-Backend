package com.veloraa.discovery.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;

/**
 * A discovered business in the GLOBAL, deduped pool. Shared across organizations;
 * an org's private pipeline state lives on {@link OrgLead}, never here.
 */
@Entity
@Table(name = "leads")
public class Lead extends BaseEntity {

    @Column(name = "source", nullable = false, updatable = false)
    private String source = "OSM";

    @Column(name = "source_ref")
    private String sourceRef;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "category")
    private String category;

    @Column(name = "country")
    private String country;

    @Column(name = "state")
    private String state;

    @Column(name = "city")
    private String city;

    @Column(name = "address")
    private String address;

    @Column(name = "lat")
    private Double lat;

    @Column(name = "lng")
    private Double lng;

    @Column(name = "phone")
    private String phone;

    @Column(name = "email")
    private String email;

    @Column(name = "website")
    private String website;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "socials", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> socials = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "detection", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> detection = new HashMap<>();

    @Column(name = "dedupe_hash", nullable = false, updatable = false)
    private String dedupeHash;

    protected Lead() {
    }

    Lead(String name, String dedupeHash) {
        this.name = name;
        this.dedupeHash = dedupeHash;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public String getCountry() {
        return country;
    }

    public String getCity() {
        return city;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getWebsite() {
        return website;
    }

    public boolean hasWebsite() {
        return website != null && !website.isBlank();
    }

    void setSourceRef(String sourceRef) {
        this.sourceRef = sourceRef;
    }

    void setCategory(String category) {
        this.category = category;
    }

    void setLocation(String country, String state, String city, String address, Double lat, Double lng) {
        this.country = country;
        this.state = state;
        this.city = city;
        this.address = address;
        this.lat = lat;
        this.lng = lng;
    }

    void setContact(String phone, String email, String website) {
        this.phone = phone;
        this.email = email;
        this.website = website;
    }

    /** Fill in a contact email discovered later (e.g. scraped from the site) — only if we have none. */
    void enrichEmail(String email) {
        if ((this.email == null || this.email.isBlank()) && email != null && !email.isBlank()) {
            this.email = email;
        }
    }

    /** Clear a confirmed-undeliverable email (e.g. a hard bounce) so no org wastes another send on it. */
    void invalidateEmail() {
        this.email = null;
    }

    void setSocials(Map<String, Object> socials) {
        this.socials = socials != null ? socials : new HashMap<>();
    }

    void setDetection(Map<String, Object> detection) {
        this.detection = detection != null ? detection : new HashMap<>();
    }
}
