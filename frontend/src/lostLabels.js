// Libellés du module LOST (SC-38 à SC-40).
export const objetTypes = { PERDU: "Perdu", TROUVE: "Trouvé" };

export const objetCategories = {
  ELECTRONIQUE: "Électronique", PAPIERS: "Cartes et papiers", CLES: "Clés", VETEMENTS: "Vêtements",
  SACS: "Sacs", LIVRES: "Livres et fournitures", ACCESSOIRES: "Bijoux et accessoires", AUTRE: "Autre",
};

export const objetStatus = {
  OUVERT: "Ouvert", EN_VERIFICATION: "En vérification", RESTITUE: "Restitué", CLOTURE: "Clôturé",
};

export const demandeStatus = { EN_ATTENTE: "En attente", ACCEPTEE: "Acceptée", REFUSEE: "Refusée" };

export const PHOTO_TYPES = ["image/jpeg", "image/png", "image/webp"];
export const PHOTO_MAX = 2 * 1024 * 1024;

/** Date d'objet (AAAA-MM-JJ) affichée « 07/12/2026 ». */
export function dayLabel(date) {
  if (!date) return "";
  const [y, m, d] = date.split("-");
  return d + "/" + m + "/" + y;
}

/** Envoie la photo telle quelle (corps binaire) ; le serveur vérifie son contenu. */
export async function uploadPhoto(id, file, token) {
  const response = await fetch("/api/objets/" + id + "/photo", {
    method: "PUT", headers: { "Content-Type": file.type, Authorization: "Bearer " + token, Accept: "application/json" },
    body: file,
  });
  if (!response.ok) {
    const detail = await response.json().catch(() => null);
    const error = new Error(detail?.message || "La photo n’a pas pu être envoyée.");
    error.status = response.status;
    throw error;
  }
  return response.json();
}

/** Contrôle côté navigateur, avant envoi (le serveur refait les mêmes vérifications). */
export function photoError(file) {
  if (!file) return "";
  if (!PHOTO_TYPES.includes(file.type)) return "Formats acceptés : JPG, PNG ou WebP.";
  if (file.size > PHOTO_MAX) return "La photo doit peser 2 Mo au plus.";
  return "";
}
