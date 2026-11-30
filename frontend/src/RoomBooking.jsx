import { useState } from "react";
import { api } from "./api";
import RoomPeriod from "./RoomPeriod";

export default function RoomBooking({ room, period, token, endSession, done, cancel }) {
  const [value, setValue] = useState(period);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      const booking = await api("/reservations", {
        method: "POST", token, body: { salleId: room.id, debut: value.debut, fin: value.fin },
      });
      done(booking);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return <section className="card">
    <h2>Réserver {room.nom}</h2>
    <form onSubmit={submit}>
      <RoomPeriod bookable required value={value} onChange={setValue} />
      {room.prioriteEnseignantRequise && value.debut === period.debut && value.fin === period.fin &&
        <p>Cette réservation remplacera les réservations étudiantes sur ce créneau. Les étudiants concernés seront prévenus par e-mail.</p>}
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="action-group">
        <button className="primary" disabled={busy}>{busy ? "Réservation en cours…" : "Confirmer la réservation"}</button>
        <button type="button" className="secondary" disabled={busy} onClick={cancel}>Retour au catalogue</button>
      </div>
    </form>
  </section>;
}
