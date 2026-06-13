package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditFacade;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

/**
 * Base for credit tests. Lives in the {@code internal} package so it can reach the
 * package-private repositories and enums. Each test starts from a clean identity +
 * org + credit graph (FK cascade truncate).
 */
@SpringBootTest
@ActiveProfiles("local")
abstract class AbstractCreditTest {

    @Autowired
    protected CreditFacade credit;
    @Autowired
    protected CreditMaintenanceService maintenance;
    @Autowired
    protected CreditWalletRepository wallets;
    @Autowired
    protected CreditLotRepository lots;
    @Autowired
    protected CreditLedgerRepository ledger;
    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void resetDb() {
        // Truncating users cascades through organizations, wallets, lots, and the ledger.
        jdbc.execute("TRUNCATE TABLE users CASCADE");
    }

    /** Insert a user + personal organization (satisfying FKs) and return the org id. */
    protected UUID seedOrganization() {
        UUID userId = UuidV7.generate();
        String suffix = userId.toString().substring(0, 8);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        return orgId;
    }

    protected UUID walletIdOf(UUID organizationId) {
        return wallets.findByOrganizationId(organizationId).orElseThrow().getId();
    }
}
