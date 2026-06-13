package com.veloraa.auth.internal;

import com.veloraa.auth.api.UserDirectoryFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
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
    public long userCount() {
        return users.count();
    }
}
