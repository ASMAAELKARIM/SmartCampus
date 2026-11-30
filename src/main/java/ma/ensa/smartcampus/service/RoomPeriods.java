package ma.ensa.smartcampus.service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import ma.ensa.smartcampus.exception.RequeteInvalideException;

final class RoomPeriods {
    static final ZoneId CAMPUS = ZoneId.of("Africa/Casablanca");
    static final LocalTime MORNING_START = LocalTime.of(8, 0);
    static final LocalTime MORNING_END = LocalTime.NOON;
    static final LocalTime AFTERNOON_START = LocalTime.of(14, 0);
    static final LocalTime AFTERNOON_END = LocalTime.of(18, 0);

    private RoomPeriods() {}

    static void requireOrdered(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new RequeteInvalideException("Renseignez un début et une fin strictement postérieure.");
        }
    }

    static void requireBookable(LocalDateTime start, LocalDateTime end) {
        requireOrdered(start, end);
        var from = start.toLocalTime();
        var to = end.toLocalTime();
        boolean morning = !from.isBefore(MORNING_START) && !to.isAfter(MORNING_END);
        boolean afternoon = !from.isBefore(AFTERNOON_START) && !to.isAfter(AFTERNOON_END);
        if (!start.toLocalDate().equals(end.toLocalDate()) || !(morning || afternoon)) {
            throw new RequeteInvalideException("Choisissez un créneau le même jour, entre 8 h et 12 h ou entre 14 h et 18 h.");
        }
    }
}
