package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;
import ma.ensa.smartcampus.entity.UserRole;
import ma.ensa.smartcampus.model.StatutReservation;

public record AdminReservationDetails(long id, long salleId, String salle, String batiment,
        LocalDateTime debut, LocalDateTime fin, StatutReservation statut, String motif,
        String titulaire, UserRole profil, Long serieId) {}
