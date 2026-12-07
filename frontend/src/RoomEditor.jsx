import { useState } from "react";
import { api } from "./api";
import { equipment } from "./roomEquipment";

export default function RoomEditor({ mode, room, token, cancel, done, endSession }) {
  const deleting = mode === "delete";
  const creating = mode === "create";
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(event) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const pmr = form.get("accessiblePmr");
    const body = deleting ? undefined : {
      nom: form.get("nom").trim(), batiment: form.get("batiment").trim(),
      capacite: Number(form.get("capacite")), equipements: form.getAll("equipements"),
      accessiblePmr: pmr === "" ? null : pmr === "true",
      validationRequise: form.get("validationRequise") === "true",
    };
    setBusy(true);
    setError("");
    try {
      const saved = await api(creating ? "/salles" : "/salles/" + room.id, {
        token, method: deleting ? "DELETE" : creating ? "POST" : "PUT", body,
      });
      done(saved);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }
  return (
    <section className="card room-editor">
      <h1>{deleting ? "Supprimer une salle" : creating ? "Ajouter une salle" : "Modifier la salle"}</h1>
      <form onSubmit={submit}>
        {deleting ? <p>Confirmer la suppression de <strong>{room.nom}</strong> ({room.batiment || "bâtiment à renseigner"}) ?</p> : <>
          <div className="pair">
            <label>Nom de la salle<input required minLength={2} maxLength={100} name="nom" defaultValue={room?.nom} /></label>
            <label>Bâtiment<input required maxLength={100} name="batiment" defaultValue={room?.batiment ?? ""} /></label>
          </div>
          <div className="pair">
            <label>Capacité<input required type="number" min="1" max="2147483647" step="1" name="capacite" defaultValue={room?.capacite} /></label>
            <label>Accessibilité PMR<select name="accessiblePmr" defaultValue={String(room?.accessiblePmr ?? "")}>
              <option value="">À renseigner</option><option value="true">Accessible</option><option value="false">Non accessible</option>
            </select></label>
          </div>
          <label>Réservations
            <select name="validationRequise" defaultValue={String(room?.validationRequise ?? false)}>
              <option value="false">Confirmation immédiate (règles automatiques)</option>
              <option value="true">Soumises à validation administrative (amphithéâtre, laboratoire…)</option>
            </select></label>
          <fieldset><legend>Équipements</legend>
            <div className="room-equipment">{Object.entries(equipment).map(([key, label]) =>
              <label key={key}><input type="checkbox" name="equipements" value={key}
                defaultChecked={room?.equipements?.includes(key)} /> {label}</label>)}</div>
          </fieldset>
        </>}
        {error && <p className="notice error" role="alert">{error}</p>}
        <div className="action-group"><button type="submit" className="primary" disabled={busy}>
          {deleting ? "Confirmer la suppression" : "Enregistrer"}</button>
          <button type="button" className="secondary" disabled={busy} onClick={cancel}>Annuler</button></div>
      </form>
    </section>
  );
}
