package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

public record ReservationRequest(@NotNull @Positive Long salleId, @NotNull LocalDateTime debut,
        @NotNull LocalDateTime fin) {}
