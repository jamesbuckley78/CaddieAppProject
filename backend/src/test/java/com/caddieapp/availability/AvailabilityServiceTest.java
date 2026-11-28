package com.caddieapp.availability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.caddieapp.caddie.Caddie;
import com.caddieapp.caddie.CaddieRepository;
import com.caddieapp.caddie.User;
import com.caddieapp.common.ApiException;
import com.caddieapp.common.Enums.BagType;
import com.caddieapp.common.Enums.Grade;
import com.caddieapp.common.Enums.QueueStatus;
import com.caddieapp.common.Enums.Role;
import com.caddieapp.loop.AssignmentService;

/** What a caddie can do to their own day - and what they can't once the admin has given them a bag. */
class AvailabilityServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneId.of("Europe/Dublin"));
    private final LocalDate today = LocalDate.now(clock);

    private final CaddieRepository caddies = mock(CaddieRepository.class);
    private final QueueEntryRepository entries = mock(QueueEntryRepository.class);
    private final AttendanceRecorder attendance = mock(AttendanceRecorder.class);
    private final AvailabilityService service = new AvailabilityService(caddies, entries, attendance,
        mock(GeoFence.class), mock(AssignmentService.class), clock);

    private QueueEntry entry;

    @BeforeEach
    void caddieCheckedInToday() {
        User user = new User("Sean Murphy", "0871234567", Role.CADDIE, "hash", false);
        Caddie caddie = new Caddie(user, Grade.SINGLE, false, 5);
        ReflectionTestUtils.setField(caddie, "id", 7L);
        entry = new QueueEntry(today, caddie, LocalDateTime.now(clock));
        when(caddies.findByUserId(1L)).thenReturn(Optional.of(caddie));
        when(entries.findForUpdate(today, 7L)).thenReturn(Optional.of(entry));
    }

    @Test
    void caddieCantGiveThemselvesCalledOrOut() {
        assertThatThrownBy(() -> service.changeStatus(1, QueueStatus.CALLED, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.changeStatus(1, QueueStatus.OUT, null)).isInstanceOf(ApiException.class);
        assertThat(entry.getStatus()).isEqualTo(QueueStatus.AVAILABLE);
    }

    @Test
    void calledCaddieCantChangeStatusOrCheckOut() {
        entry.call(BagType.SINGLE, LocalDateTime.now(clock));

        assertThatThrownBy(() -> service.changeStatus(1, QueueStatus.FOOD, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.checkOut(1)).isInstanceOf(ApiException.class);
        assertThat(entry.getStatus()).isEqualTo(QueueStatus.CALLED);
        verify(attendance, never()).checkedOut(anyLong(), any(), any());
    }

    @Test
    void caddieOutOnCourseCantCheckOut() {
        entry.call(BagType.SINGLE, LocalDateTime.now(clock));
        entry.sendOut();

        assertThatThrownBy(() -> service.checkOut(1)).isInstanceOf(ApiException.class);
        assertThat(entry.getStatus()).isEqualTo(QueueStatus.OUT);
    }

    @Test
    void waitingCaddieCanGetFoodAndCheckOut() {
        service.changeStatus(1, QueueStatus.FOOD, null);
        assertThat(entry.getStatus()).isEqualTo(QueueStatus.FOOD);

        service.checkOut(1);
        assertThat(entry.getStatus()).isEqualTo(QueueStatus.OFF);
        verify(attendance).checkedOut(7L, today, LocalDateTime.now(clock));
    }
}
