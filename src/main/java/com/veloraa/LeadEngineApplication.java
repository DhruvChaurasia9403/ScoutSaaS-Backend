package com.veloraa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the Veloraa B2B Lead Engine.
 *
 * <p>This is a modular monolith: every feature lives in its own package under
 * {@code com.veloraa.*} (auth, org, credit, discovery, intelligence, ...), and
 * modules talk to each other only through their {@code api} facades and Spring
 * application events - never by reaching into another module's internals.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class LeadEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(LeadEngineApplication.class, args);
    }
}
