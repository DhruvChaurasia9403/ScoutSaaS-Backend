package com.veloraa.auth.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.internal.ReferralService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's referral code/stats, and applying a code after signing up. */
@RestController
@RequestMapping("/api/v1/referrals")
class ReferralController {

    private final ReferralService referrals;

    ReferralController(ReferralService referrals) {
        this.referrals = referrals;
    }

    @GetMapping("/me")
    ReferralService.ReferralStats me(@AuthenticationPrincipal AuthPrincipal principal) {
        return referrals.stats(principal.userId());
    }

    @PostMapping("/claim")
    ReferralService.ClaimResult claim(@AuthenticationPrincipal AuthPrincipal principal,
                                      @RequestBody ClaimRequest body) {
        return referrals.claim(principal.userId(), body.code());
    }

    record ClaimRequest(String code) {
    }
}
