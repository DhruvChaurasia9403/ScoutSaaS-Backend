package com.veloraa.team.api;

import java.util.List;

/**
 * An organization's team for the settings UI: current members, outstanding invites, and how
 * many of the plan's seats are used (members + pending invites) out of the total.
 */
public record TeamView(
        int seatsUsed,
        int seatsTotal,
        List<TeamMemberView> members,
        List<TeamInviteView> invites) {
}
