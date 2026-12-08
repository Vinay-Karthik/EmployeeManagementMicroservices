package org.example.employeemanagement;

import com.github.benmanes.caffeine.cache.Cache;
import org.example.employeemanagement.dto.HolidayDto;
import org.example.employeemanagement.dto.UpdateLeavePolicyRequest;
import org.example.employeemanagement.entity.LeaveType;
import org.example.employeemanagement.repository.HolidayRepository;
import org.example.employeemanagement.service.HolidayService;
import org.example.employeemanagement.service.LeaveService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CaffeineCacheIntegrationTest {

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private HolidayService holidayService;

    @Autowired
    private HolidayRepository holidayRepository;

    @Autowired
    private LeaveService leaveService;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> Objects.requireNonNull(cacheManager.getCache(name)).clear());
        holidayRepository.deleteAll();
    }

    @Test
    void registersCaffeineCacheManagerWithStatsEnabled() {
        assertInstanceOf(CaffeineCacheManager.class, cacheManager);
        for (String name : new String[]{"users", "admins", "departments", "leavePolicies", "holidays"}) {
            org.springframework.cache.Cache springCache = cacheManager.getCache(name);
            assertNotNull(springCache, "Expected cache: " + name);
            assertInstanceOf(CaffeineCache.class, springCache);
        }
    }

    @Test
    void cachesHolidaysAndLeavePoliciesAndEvictsOnUpdate() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);

        HolidayDto created = holidayService.create(HolidayDto.builder()
                .holidayDate(LocalDate.of(2026, 12, 25))
                .name("Christmas")
                .paid(true)
                .build());

        // First call misses cache, second call hits Caffeine cache
        Set<LocalDate> firstRead = holidayService.getHolidayDatesBetween(from, to);
        Set<LocalDate> secondRead = holidayService.getHolidayDatesBetween(from, to);
        assertEquals(Set.of(LocalDate.of(2026, 12, 25)), firstRead);
        assertEquals(firstRead, secondRead);

        CaffeineCache holidaysCache = (CaffeineCache) Objects.requireNonNull(cacheManager.getCache("holidays"));
        Cache<Object, Object> nativeHolidays = holidaysCache.getNativeCache();
        assertTrue(nativeHolidays.stats().hitCount() >= 1);

        // Deleting holiday evicts the cache
        holidayService.delete(created.getId());
        assertNull(holidaysCache.get(from + ":" + to));

        // Leave policies cache hit + eviction on updatePolicy
        assertFalse(leaveService.getAllPolicies().isEmpty());
        assertFalse(leaveService.getAllPolicies().isEmpty());

        CaffeineCache policiesCache = (CaffeineCache) Objects.requireNonNull(cacheManager.getCache("leavePolicies"));
        assertTrue(policiesCache.getNativeCache().stats().hitCount() >= 1);

        leaveService.updatePolicy(LeaveType.ANNUAL, UpdateLeavePolicyRequest.builder()
                .annualAllowance(BigDecimal.valueOf(20))
                .paid(true)
                .carryForwardMax(BigDecimal.valueOf(5))
                .requiresApproval(true)
                .build());
        assertEquals(0L, policiesCache.getNativeCache().estimatedSize());
    }
}
