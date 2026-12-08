import { equipment } from "./roomEquipment";

export const incidentTypes = {
  EQUIPEMENT: "Équipement", INFRASTRUCTURE: "Infrastructure", VANDALISME: "Vandalisme",
  ACCIDENT: "Accident", AUTRE: "Autre",
};

export const incidentPriorities = { FAIBLE: "Faible", MOYEN: "Moyen", ELEVE: "Élevé", CRITIQUE: "Critique" };

export const incidentStatus = { SIGNALE: "Signalé", EN_COURS: "En cours", RESOLU: "Résolu", REJETE: "Rejeté" };

/** Date et heure du campus, ex. « 07/12/2026 14:05 ». */
export function campusDateTime(instant) {
  return instant ? new Date(instant).toLocaleString("fr-FR", {
    timeZone: "Africa/Casablanca", day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit",
  }) : "";
}

/** SC-52 : avertissement d'un incident ouvert, ex. « Projecteur signalé en panne ». */
export function incidentWarning(alert) {
  const what = alert.equipement ? (equipment[alert.equipement] || alert.equipement) : incidentTypes[alert.type];
  return what + (alert.statut === "EN_COURS" ? " : réparation en cours" : alert.equipement ? " signalé en panne" : " : incident signalé");
}
