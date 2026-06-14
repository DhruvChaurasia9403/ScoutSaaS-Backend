package com.veloraa.bulk.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.bulk.api.BulkJobView;
import com.veloraa.bulk.api.BulkPreview;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloraa.bulk.internal.BulkSendService;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Bulk auto-send: preview the cost, start a background job, poll status, cancel. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/bulk-send")
class BulkController {

    private final BulkSendService bulk;
    private final OrgAccessFacade orgAccess;

    BulkController(BulkSendService bulk, OrgAccessFacade orgAccess) {
        this.bulk = bulk;
        this.orgAccess = orgAccess;
    }

    @GetMapping("/preview")
    BulkPreview preview(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return bulk.preview(orgId, principal.userId());
    }

    @PostMapping
    BulkJobView start(@PathVariable UUID orgId, @RequestBody(required = false) StartRequest body,
                      @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        boolean notify = body == null || body.notifyOnComplete() == null || body.notifyOnComplete();
        return bulk.start(orgId, principal.userId(), notify);
    }

    @GetMapping
    ResponseEntity<BulkJobView> latest(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return bulk.latest(orgId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{jobId}/cancel")
    BulkJobView cancel(@PathVariable UUID orgId, @PathVariable UUID jobId,
                       @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return bulk.cancel(orgId, jobId);
    }

    /** {@code notify} defaults to true when the body or field is omitted. */
    record StartRequest(@JsonProperty("notify") Boolean notifyOnComplete) {
    }
}
