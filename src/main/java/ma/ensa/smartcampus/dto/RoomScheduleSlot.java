package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;

public record RoomScheduleSlot(LocalDateTime debut, LocalDateTime fin, Etat etat) {
    public enum Etat { LIBRE, RESERVE_ETUDIANT, RESERVE_ENSEIGNANT, BLOQUE }
}
