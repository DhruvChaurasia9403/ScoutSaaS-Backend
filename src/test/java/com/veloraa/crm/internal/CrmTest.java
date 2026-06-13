package com.veloraa.crm.internal;

import com.veloraa.crm.api.ActivityView;
import com.veloraa.crm.api.CrmActivityType;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("local")
class CrmTest {

    @Autowired
    private CrmFacade crm;
    @Autowired
    private DiscoveryFacade discovery;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
    }

    @Test
    void legalTransitionMovesStageAndRecordsActivity() {
        Seed seed = seed();
        var updated = crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.CONTACTED, seed.userId);

        assertThat(updated.stage()).isEqualTo(LeadStage.CONTACTED);
        assertThat(discovery.getLead(seed.orgId, seed.orgLeadId).orElseThrow().stage())
                .isEqualTo(LeadStage.CONTACTED);

        List<ActivityView> timeline = crm.timeline(seed.orgId, seed.orgLeadId);
        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).type()).isEqualTo(CrmActivityType.STAGE_CHANGED);
    }

    @Test
    void illegalTransitionIsRejectedAndStageUnchanged() {
        Seed seed = seed();
        assertThatThrownBy(() -> crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.WON, seed.userId))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));

        assertThat(discovery.getLead(seed.orgId, seed.orgLeadId).orElseThrow().stage())
                .isEqualTo(LeadStage.NEW);
        assertThat(crm.timeline(seed.orgId, seed.orgLeadId)).isEmpty();
    }

    @Test
    void sameStageIsRejected() {
        Seed seed = seed();
        assertThatThrownBy(() -> crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.NEW, seed.userId))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @Test
    void canWalkTheFullPipeline() {
        Seed seed = seed();
        crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.CONTACTED, seed.userId);
        crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.QUALIFIED, seed.userId);
        crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.PROPOSAL_SENT, seed.userId);
        var won = crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.WON, seed.userId);

        assertThat(won.stage()).isEqualTo(LeadStage.WON);
        assertThat(crm.timeline(seed.orgId, seed.orgLeadId)).hasSize(4);
    }

    @Test
    void addNoteRecordsNoteAndActivity() {
        Seed seed = seed();
        crm.addNote(seed.orgId, seed.orgLeadId, "Called the owner, interested.", seed.userId);

        assertThat(crm.listNotes(seed.orgId, seed.orgLeadId)).hasSize(1);
        assertThat(crm.timeline(seed.orgId, seed.orgLeadId))
                .anyMatch(a -> a.type() == CrmActivityType.NOTE_ADDED);
    }

    private record Seed(UUID userId, UUID orgId, UUID orgLeadId) {
    }

    private Seed seed() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, dedupe_hash) VALUES (?, ?, ?)",
                leadId, "Test Biz", UUID.randomUUID().toString());
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, "NEW");
        return new Seed(userId, orgId, orgLeadId);
    }
}
