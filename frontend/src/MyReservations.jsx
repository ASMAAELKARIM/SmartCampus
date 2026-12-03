import { useEffect, useState } from "react";
import { api } from "./api";
import RoomBooking from "./RoomBooking";
import { periodLabel } from "./RoomTimetable";

export default function MyReservations({ token, endSession, close }) {
  const [items, setItems] = useState(null);
  const [rooms, setRooms] = useState(null);
  const [editing, setEditing] = useState(null);
  const [confirmId, setConfirmId] = useState(null);
  const [busy, setBusy] = useState(false);
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    const options = { token, signal: controller.signal };
    Promise.all([api("/reservations", options), api("/salles", options)])
      .then(([bookings, catalog]) => {
        if (!controller.signal.aborted) { setItems(bookings); setRooms(catalog); }
      })
      .catch(err => {
        if (controller.signal.aborted) return;
        if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => controller.abort();
  }, [token, revision, endSession]);

  function refresh(message) {
    setNotice(message);
    setError("");
    setItems(null);
    setEditing(null);
    setConfirmId(null);
    setRevision(n => n + 1);
  }

  async function cancelBooking(id) {
    setBusy(true);
    try {
      await api("/reservations/" + id, { method: "DELETE", token });
      refresh("Réservation annulée.");
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  if (editing) {
    return <RoomBooking key={editing.id} room={{ id: editing.salleId, nom: editing.salle }}
      rooms={rooms} reservationId={editing.id} period={editing} token={token} endSession={endSession}
      cancel={() => refresh("")} done={() => refresh("Réservation modifiée.")} />;
  }
  return <section className="dashboard">
    <div className="dash-head"><h1>Mes réservations</h1>
      <button className="secondary" disabled={busy} onClick={close}>Retour aux salles</button></div>
    {notice && <p role="status">{notice}</p>}
    {error && <p role="alert">{error} <button onClick={() => refresh("")}>Actualiser</button></p>}
    {items === null ? !error && <p>Chargement…</p> : items.length === 0 ? <p>Aucune réservation à venir.</p> :
      <ul className="room-results">{items.map(r => <li className="list-panel" key={r.id}>
        <h2>{r.salle}</h2><p>{r.batiment}</p><p>{periodLabel(r.debut, r.fin)}</p>
        {confirmId === r.id ? <>
          <p>Annuler cette réservation et libérer la salle ?</p>
          <div className="action-group"><button className="primary" disabled={busy} onClick={() => cancelBooking(r.id)}>Confirmer l’annulation</button>
            <button className="secondary" disabled={busy} onClick={() => setConfirmId(null)}>Conserver</button></div>
        </> : <div className="action-group">
          <button className="secondary" disabled={busy} onClick={() => setEditing(r)}>Modifier</button>
          <button className="secondary" disabled={busy} onClick={() => setConfirmId(r.id)}>Annuler</button>
        </div>}
      </li>)}</ul>}
  </section>;
}
