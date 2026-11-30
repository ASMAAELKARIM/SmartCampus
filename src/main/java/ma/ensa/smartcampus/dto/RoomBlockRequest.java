package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

public record RoomBlockRequest(@NotNull LocalDateTime debut, @NotNull LocalDateTime fin,
        @NotBlank @Size(max = 300) String motif) {}
