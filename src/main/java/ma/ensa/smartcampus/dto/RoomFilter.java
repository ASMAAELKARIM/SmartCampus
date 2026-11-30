package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import ma.ensa.smartcampus.model.TypeEquipement;

public record RoomFilter(
        @Positive(message = "La capacité minimale doit être supérieure à zéro.") Integer capaciteMin,
        TypeEquipement equipement, String batiment, Boolean accessiblePmr,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime debut,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fin) {}
