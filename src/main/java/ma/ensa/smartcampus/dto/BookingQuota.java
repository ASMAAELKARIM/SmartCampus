package ma.ensa.smartcampus.dto;

import ma.ensa.smartcampus.entity.UserRole;

/**
 * Utilisation des règles de réservation par le compte connecté (page d'accueil).
 * Les plafonds valent null pour un enseignant, qui n'a pas de quota.
 */
public record BookingQuota(UserRole profil, long minutesCetteSemaine, Integer heuresMaxParSemaine,
        long reservationsAVenir, Integer reservationsAVenirMax, int horizonJours) {}
