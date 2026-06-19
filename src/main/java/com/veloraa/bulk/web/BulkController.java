package com.veloraa.bulk.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.bulk.api.BulkAudience;
import com.veloraa.bulk.api.BulkJobView;
import com.veloraa.bulk.api.BulkPreview;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloraa.bulk.internal.BulkSendService;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.SubscriptionFacade;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Bulk auto-send: preview the cost, start a background job, poll status, cancel. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/bulk-send")
class BulkController {

    private final BulkSendService bulk;
    private final OrgAccessFacade orgAccess;
    private final SubscriptionFacade subscriptions;

    BulkController(BulkSendService bulk, OrgAccessFacade orgAccess, SubscriptionFacade subscriptions) {
        this.bulk = bulk;
        this.orgAccess = orgAccess;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/preview")
    BulkPreview preview(@PathVariable UUID orgId,
                        @RequestParam(required = false) LeadStage stage,
                        @RequestParam(defaultValue = "false") boolean savedOnly,
                        @RequestParam(required = false) Boolean hasPhone,
                        @RequestParam(required = false) Boolean hasWebsite,
                        @RequestParam(required = false) Integer limit,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return bulk.preview(orgId, principal.userId(),
                new BulkAudience(stage, savedOnly, hasPhone, hasWebsite, limit));
    }

    @PostMapping
    BulkJobView start(@PathVariable UUID orgId, @RequestBody(required = false) StartRequest body,
                      @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        if (!subscriptions.entitled(orgId, Feature.BULK)) {
            throw AppException.forbidden("Bulk auto-send is a Pro feature — upgrade your plan to send to your whole roster at once.");
        }
        StartRequest req = body == null ? new StartRequest(null, null, false, null, null, null) : body;
        boolean notify = req.notifyOnComplete() == null || req.notifyOnComplete();
        BulkAudience audience = new BulkAudience(
                req.stage(), req.savedOnly() != null && req.savedOnly(),
                req.hasPhone(), req.hasWebsite(), req.limit());
        return bulk.start(orgId, principal.userId(), notify, audience);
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

    /**
     * Body for starting an auto-send. {@code notify} defaults to true when omitted; the rest describe
     * the audience (all optional): {@code stage} restricts to one pipeline stage, {@code savedOnly}
     * limits to starred leads, {@code hasPhone}/{@code hasWebsite} narrow by channel, and {@code limit}
     * caps how many businesses get emailed this run.
     */
    record StartRequest(@JsonProperty("notify") Boolean notifyOnComplete, LeadStage stage,
                        Boolean savedOnly, Boolean hasPhone, Boolean hasWebsite, Integer limit) {
    }
}
