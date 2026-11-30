package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;

public record RoomBlockDetails(long id, LocalDateTime debut, LocalDateTime fin, String motif) {}
