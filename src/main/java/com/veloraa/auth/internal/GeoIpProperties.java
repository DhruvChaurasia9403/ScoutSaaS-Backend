package com.veloraa.auth.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Binds {@code veloraa.geoip.*} — optional, city-level IP geolocation used to plot
 * approximate user locations on the admin globe.
 *
 * <p>Disabled by default: tracking people's locations is a privacy/consent decision,
 * so nothing is looked up or stored until {@code enabled=true}. {@code urlTemplate}
 * defaults to ipapi.co's keyless HTTPS endpoint (fine for getting started); for
 * production/commercial use, point it at a keyed provider you have terms with.
 */
@ConfigurationProperties(prefix = "veloraa.geoip")
public class GeoIpProperties {

    private boolean enabled = false;
    /** {ip} is substituted with the client IP. Response must expose latitude/longitude/city/country_name. */
    private String urlTemplate = "https://ipapi.co/{ip}/json/";
    /** Don't re-geolocate a user more often than this. */
    private Duration refreshAfter = Duration.ofDays(7);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getUrlTemplate() {
        return urlTemplate;
    }

    public void setUrlTemplate(String urlTemplate) {
        this.urlTemplate = urlTemplate;
    }

    public Duration getRefreshAfter() {
        return refreshAfter;
    }

    public void setRefreshAfter(Duration refreshAfter) {
        this.refreshAfter = refreshAfter;
    }
}
