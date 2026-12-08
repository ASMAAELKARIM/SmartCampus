package ma.ensa.smartcampus.dto;

import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.model.TypeIncident;

/** SC-52 : incident encore ouvert sur une salle, affiché comme avertissement aux utilisateurs. */
public record RoomAlert(String reference, TypeIncident type, TypeEquipement equipement, StatutIncident statut) {}
