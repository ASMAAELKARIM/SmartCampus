export const reservationStatus = {
  CONFIRMEE: "Confirmée",
  EN_ATTENTE: "En attente de validation",
  REFUSEE: "Refusée",
  ANNULEE: "Annulée",
  REMPLACEE: "Remplacée",
  LIBEREE: "Libérée",
};

export function isActive(statut) {
  return statut === "CONFIRMEE" || statut === "EN_ATTENTE";
}
