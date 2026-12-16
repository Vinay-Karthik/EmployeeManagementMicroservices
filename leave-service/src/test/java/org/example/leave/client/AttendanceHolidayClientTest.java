package org.example.leave.client;

import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttendanceHolidayClientTest {

    @Test
    @SuppressWarnings("unchecked")
    void returnsEmptySetWhenAttendanceServiceIsUnavailable() {
        ObjectProvider<AttendanceHolidayFeignClient> provider = mock(ObjectProvider.class);
        AttendanceHolidayFeignClient feignClient = mock(AttendanceHolidayFeignClient.class);
        when(provider.getIfAvailable()).thenReturn(feignClient);

        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://attendance-service/internal/holidays/dates",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null);
        when(feignClient.findHolidayDatesBetween("2026-12-01", "2026-12-05"))
                .thenThrow(new FeignException.ServiceUnavailable("unavailable", request, null, Map.of()));

        AttendanceHolidayClient client = new AttendanceHolidayClient(provider);
        Set<LocalDate> holidays = client.findHolidayDatesBetween(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 5));

        assertThat(holidays).isEmpty();
    }
}
