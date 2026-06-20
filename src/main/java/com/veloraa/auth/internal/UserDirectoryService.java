package com.veloraa.auth.internal;

import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.shared.geo.GeoBucket;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
class UserDirectoryService implements UserDirectoryFacade {

    private final UserRepository users;

    UserDirectoryService(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> emailsByIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> emails = new HashMap<>();
        users.findAllById(userIds).forEach(user -> emails.put(user.getId(), user.getEmail()));
        return emails;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserContact> findContact(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return users.findById(userId)
                .map(user -> new UserContact(user.getId(), user.getEmail(), user.getName()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findIdByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        // Emails are stored normalised (trim + lowercase) at registration.
        return users.findByEmail(email.trim().toLowerCase(java.util.Locale.ROOT)).map(User::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public long userCount() {
        return users.count();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> adminUserIds() {
        return users.findAdminIds();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserContact> allContacts() {
        // Loads every user — fine at current scale; page this if the user base grows large.
        return users.findAll().stream()
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank())
                .map(u -> new UserContact(u.getId(), u.getEmail(), u.getName()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<GeoBucket> userGeoDistribution(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        return users.aggregateUserGeo(safeLimit).stream()
                .map(row -> new GeoBucket(
                        ((Number) row[0]).doubleValue(),
                        ((Number) row[1]).doubleValue(),
                        row[2] == null ? null : row[2].toString(),
                        ((Number) row[3]).longValue()))
                .toList();
    }
}
