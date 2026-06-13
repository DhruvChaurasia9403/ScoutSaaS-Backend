package com.veloraa.auth.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.api.CreatedPat;
import com.veloraa.auth.api.PatFacade;
import com.veloraa.auth.api.PatView;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Manage personal access tokens (MCP credentials). The owner is the logged-in user. */
@RestController
@RequestMapping("/api/v1/pats")
class PatController {

    private final PatFacade pats;

    PatController(PatFacade pats) {
        this.pats = pats;
    }

    @PostMapping
    CreatedPat create(@RequestBody CreatePatRequest request, @AuthenticationPrincipal AuthPrincipal principal) {
        return pats.create(principal.userId(), request.organizationId(), request.name(), request.scope());
    }

    @GetMapping
    List<PatView> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return pats.list(principal.userId());
    }

    @DeleteMapping("/{patId}")
    ResponseEntity<Void> revoke(@PathVariable UUID patId, @AuthenticationPrincipal AuthPrincipal principal) {
        pats.revoke(principal.userId(), patId);
        return ResponseEntity.noContent().build();
    }

    record CreatePatRequest(UUID organizationId, String name, String scope) {
    }
}
