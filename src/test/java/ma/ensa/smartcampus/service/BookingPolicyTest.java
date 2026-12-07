package ma.ensa.smartcampus.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import org.junit.jupiter.api.Test;

/** Règles de réservation testées avec une horloge figée (mardi 10 mars 2026, 10 h au campus). */
class BookingPolicyTest {
    static final LocalDateTime NOW = LocalDateTime.parse("2026-03-10T10:00");
    final BookingPolicy policy = new BookingPolicy(
            Clock.fixed(NOW.atZone(ZoneId.of("Africa/Casablanca")).toInstant(), ZoneId.of("UTC")), 8, 3, 14, 60, 24, 15);

    @Test
    void horizonDependsOnProfile() {
        assertDoesNotThrow(() -> policy.requireWithinHorizon(false, NOW.plusDays(14)));
        assertThrows(RequeteInvalideException.class, () -> policy.requireWithinHorizon(false, NOW.plusDays(15)));
        assertDoesNotThrow(() -> policy.requireWithinHorizon(true, NOW.plusDays(60)));
        assertThrows(RequeteInvalideException.class, () -> policy.requireWithinHorizon(true, NOW.plusDays(61)));
    }

    @Test
    void quotaAllowsExactlyEightHoursAndThreeBookings() {
        assertNull(policy.studentQuotaExcess(3, Duration.ofHours(8)));
        assertNotNull(policy.studentQuotaExcess(4, Duration.ofHours(1)));
        assertNotNull(policy.studentQuotaExcess(1, Duration.ofHours(8).plusMinutes(30)));
    }

    @Test
    void teacherPriorityNeedsTwentyFourHoursNotice() {
        assertFalse(policy.teacherMayReplaceStudents(true, NOW.plusHours(23)));
        assertFalse(policy.teacherMayReplaceStudents(true, NOW.plusHours(24)));
        assertTrue(policy.teacherMayReplaceStudents(true, NOW.plusHours(24).plusMinutes(1)));
        assertFalse(policy.teacherMayReplaceStudents(false, NOW.plusDays(3)));
    }

    @Test
    void checkInWindowIsFifteenMinutesAroundTheStart() {
        assertTrue(policy.checkInOpen(NOW.plusMinutes(15)));
        assertTrue(policy.checkInOpen(NOW.minusMinutes(15)));
        assertFalse(policy.checkInOpen(NOW.plusMinutes(16)));
        assertFalse(policy.checkInOpen(NOW.minusMinutes(16)));
    }
}
