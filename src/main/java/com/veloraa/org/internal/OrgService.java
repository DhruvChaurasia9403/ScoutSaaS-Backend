package com.veloraa.org.internal;

import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgAdminView;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import com.veloraa.org.api.OrgMembershipView;
import com.veloraa.org.api.OrgRole;
import com.veloraa.org.api.OrganizationView;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.id.UuidV7;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
class OrgService implements OrgFacade, OrgAccessFacade {

    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final SecureRandom random = new SecureRandom();

    OrgService(OrganizationRepository organizations, OrganizationMemberRepository members) {
        this.organizations = organizations;
        this.members = members;
    }

    @Override
    @Transactional
    public UUID createPersonalOrganization(UUID ownerUserId, String name, String slugSeed) {
        Organization organization = organizations.save(
                new Organization(name, uniqueSlug(slugSeed), true, ownerUserId));
        members.save(new OrganizationMember(organization.getId(), ownerUserId, OrgRole.OWNER));
        return organization.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrgMembershipView> listMembershipsForUser(UUID userId) {
        return members.findByUserId(userId).stream()
                .map(member -> organizations.findById(member.getOrganizationId())
                        .map(org -> new OrgMembershipView(
                                org.getId(), org.getName(), org.getSlug(), member.getOrgRole(), org.isPersonal()))
                        .orElse(null))
                .filter(view -> view != null)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OrganizationView> getOrganization(UUID organizationId) {
        return organizations.findById(organizationId)
                .map(org -> new OrganizationView(org.getId(), org.getName(), org.getSlug(), org.isPersonal()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrgAdminView> listAllOrganizations() {
        List<Organization> orgs = organizations.findAllByOrderByCreatedAtDesc();
        // Batch the member counts in ONE query instead of one-per-org (no N+1 across the whole table).
        java.util.Map<UUID, Long> counts = new java.util.HashMap<>();
        if (!orgs.isEmpty()) {
            for (OrganizationMemberRepository.OrgMemberCount row :
                    members.countByOrganizationIdIn(orgs.stream().map(Organization::getId).toList())) {
                counts.put(row.getOrgId(), row.getCnt());
            }
        }
        return orgs.stream()
                .map(org -> new OrgAdminView(org.getId(), org.getName(), org.getSlug(), org.isPersonal(),
                        org.getOwnerId(), org.getCreatedAt(), counts.getOrDefault(org.getId(), 0L)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrgMemberView> membersOf(UUID organizationId) {
        return members.findByOrganizationId(organizationId).stream()
                .map(member -> new OrgMemberView(member.getUserId(), member.getOrgRole(), member.getDisplayName()))
                .toList();
    }

    @Override
    @Transactional
    public void setMemberDisplayName(UUID organizationId, UUID userId, String displayName) {
        members.findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> AppException.notFound("That person isn't a member of this organization."))
                .setDisplayName(displayName);
    }

    @Override
    @Transactional(readOnly = true)
    public long memberCount(UUID organizationId) {
        return members.countByOrganizationId(organizationId);
    }

    @Override
    @Transactional
    public void addMember(UUID organizationId, UUID userId, OrgRole role) {
        if (members.findByOrganizationIdAndUserId(organizationId, userId).isPresent()) {
            return; // already a member — idempotent
        }
        members.save(new OrganizationMember(organizationId, userId, role));
    }

    @Override
    @Transactional
    public void removeMember(UUID organizationId, UUID userId) {
        OrganizationMember member = members.findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> AppException.notFound("That person isn't a member of this organization."));
        if (member.getOrgRole() == OrgRole.OWNER) {
            throw AppException.conflict("The owner can't be removed from their organization.");
        }
        members.delete(member);
    }

    @Override
    @Transactional
    public void rename(UUID organizationId, String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isBlank()) {
            throw AppException.validation("Workspace name can't be empty.");
        }
        if (trimmed.length() > 80) {
            trimmed = trimmed.substring(0, 80);
        }
        Organization org = organizations.findById(organizationId)
                .orElseThrow(() -> AppException.notFound("Organization not found."));
        org.rename(trimmed);
    }

    @Override
    @Transactional
    public void changeMemberRole(UUID organizationId, UUID userId, OrgRole role) {
        OrganizationMember member = members.findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> AppException.notFound("That person isn't a member of this organization."));
        if (member.getOrgRole() == OrgRole.OWNER) {
            throw AppException.conflict("The owner's role can't be changed.");
        }
        member.changeRole(role);
    }

    @Override
    public Optional<OrgRole> roleOf(UUID organizationId, UUID userId) {
        return members.findByOrganizationIdAndUserId(organizationId, userId).map(OrganizationMember::getOrgRole);
    }

    @Override
    public void require(UUID organizationId, UUID userId, OrgRole minimum) {
        OrgRole role = roleOf(organizationId, userId)
                .orElseThrow(() -> AppException.forbidden("You are not a member of this organization."));
        if (!role.satisfies(minimum)) {
            throw AppException.forbidden("This action requires the " + minimum + " role.");
        }
    }

    private String uniqueSlug(String seed) {
        String base = sanitize(seed);
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = base + "-" + String.format("%04x", random.nextInt(0x10000));
            if (!organizations.existsBySlug(candidate)) {
                return candidate;
            }
        }
        // Astronomically unlikely fallback that is guaranteed unique.
        return base + "-" + UuidV7.generate();
    }

    private static String sanitize(String seed) {
        if (seed == null) {
            return "org";
        }
        String cleaned = seed.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+)|(-+$)", "");
        if (cleaned.length() > 40) {
            cleaned = cleaned.substring(0, 40).replaceAll("-+$", "");
        }
        return cleaned.isEmpty() ? "org" : cleaned;
    }
}
