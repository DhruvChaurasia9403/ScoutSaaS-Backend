package com.veloraa.aicost.internal;

import com.veloraa.aicost.api.AiUsageFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
class AiUsageService implements AiUsageFacade {

    private final AiUsageRepository usage;
    private final AiUsageProperties properties;

    AiUsageService(AiUsageRepository usage, AiUsageProperties properties) {
        this.usage = usage;
        this.properties = properties;
    }

    @Override
    public void enforceDailyLimit(UUID organizationId) {
        if (countToday(organizationId) >= properties.getDailyLimit()) {
            throw new AppException(ErrorCode.RATE_LIMITED,
                    "Daily AI limit (" + properties.getDailyLimit()
                            + ") reached for this organization; it resets at 00:00 UTC.");
        }
    }

    @Override
    @Transactional
    public void record(UUID organizationId, String operation, String model) {
        usage.save(new AiUsage(organizationId, operation, model));
    }

    @Override
    public int usedToday(UUID organizationId) {
        return (int) countToday(organizationId);
    }

    private long countToday(UUID organizationId) {
        Instant startOfDay = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        return usage.countByOrganizationIdAndCreatedAtGreaterThanEqual(organizationId, startOfDay);
    }
}
