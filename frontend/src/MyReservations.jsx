import { useEffect, useState } from "react";
import { api } from "./api";
import RoomBooking from "./RoomBooking";
import { campusToday, periodLabel } from "./RoomTimetable";
import { isActive, reservationStatus } from "./reservationStatus";

export default function MyReservations({ token, endSession, close }) {
  const [items, setItems] = useState(null);
  const [rooms, setRooms] = useState(null);
  const [editing, setEditing] = useState(null);
  const [confirmId, setConfirmId] = useState(null);
  const [seriesConfirm, setSeriesConfirm] = useState(null);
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
    setSeriesConfirm(null);
    setRevision(n => n + 1);
  }

  async function act(request, message) {
    setBusy(true);
    try {
      await request();
      refresh(message);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  if (editing) {
    return <RoomBooking key={editing.id} room={{ id: editing.salleId, nom: editing.salle }}
      rooms={rooms} reservationId={editing.id} period={editing} token={token} endSession={endSession}
      cancel={() => refresh("")} done={booking => refresh(booking.statut === "EN_ATTENTE"
        ? "Modification enregistrée : elle attend la validation d’un administrateur."
        : "Réservation modifiée.")} />;
  }

  const active = items?.filter(r => isActive(r.statut)) ?? [];
  const closed = items?.filter(r => !isActive(r.statut)) ?? [];
  const today = campusToday();

  return <section className="dashboard reservations-page">
    <div className="dash-head"><h1>Mes réservations</h1>
      <button className="secondary" disabled={busy} onClick={close}>Retour aux salles</button></div>
    {notice && <p role="status">{notice}</p>}
    {error && <p role="alert">{error} <button onClick={() => refresh("")}>Actualiser</button></p>}
    {items === null ? !error && <p>Chargement…</p> : <>
      {active.length === 0 ? <p>Aucune réservation à venir.</p> : <>
        <p className="room-hours">Le jour J, confirmez votre présence entre 15 min avant et 15 min après le début :
          sans confirmation, la salle est libérée pour les autres.</p>
        <ul className="room-results">{active.map(r => <li className="list-panel" key={r.id}>
          <h2>{r.salle}</h2><p>{r.batiment}</p><p>{periodLabel(r.debut, r.fin)}</p>
          <p><span className={"status " + r.statut}>{reservationStatus[r.statut]}</span>
            {r.serieId && <> <span className="equipment-tag">Série hebdomadaire</span></>}
            {r.presenceConfirmee && <> · Présence confirmée</>}</p>
          {r.motif && <p>{r.motif}</p>}
          {seriesConfirm === r.serieId && r.serieId ? <>
            <p>Annuler toutes les dates à venir de cette série ?</p>
            <div className="action-group">
              <button className="primary" disabled={busy}
                onClick={() => act(() => api("/reservations/series/" + r.serieId, { method: "DELETE", token }),
                  "Série annulée : toutes ses dates à venir sont libérées.")}>Confirmer l’annulation de la série</button>
              <button className="secondary" disabled={busy} onClick={() => setSeriesConfirm(null)}>Conserver</button></div>
          </> : confirmId === r.id ? <>
            <p>Annuler cette réservation et libérer la salle ?</p>
            <div className="action-group">
              <button className="primary" disabled={busy}
                onClick={() => act(() => api("/reservations/" + r.id, { method: "DELETE", token }), "Réservation annulée.")}>
                Confirmer l’annulation</button>
              <button className="secondary" disabled={busy} onClick={() => setConfirmId(null)}>Conserver</button></div>
          </> : <div className="action-group">
            {r.statut === "CONFIRMEE" && !r.presenceConfirmee && r.debut.slice(0, 10) === today &&
              <button className="primary" disabled={busy}
                onClick={() => act(() => api("/reservations/" + r.id + "/presence", { method: "POST", token }),
                  "Présence confirmée. Bonne séance !")}>Je suis présent(e)</button>}
            <button className="secondary" disabled={busy} onClick={() => setEditing(r)}>Modifier</button>
            <button className="secondary" disabled={busy} onClick={() => { setSeriesConfirm(null); setConfirmId(r.id); }}>
              {r.serieId ? "Annuler cette date" : "Annuler"}</button>
            {r.serieId && <button className="secondary" disabled={busy}
              onClick={() => { setConfirmId(null); setSeriesConfirm(r.serieId); }}>Annuler toute la série</button>}
          </div>}
        </li>)}</ul>
      </>}
      {closed.length > 0 && <>
        <h2>Suivi des demandes</h2>
        <ul className="room-results">{closed.map(r => <li className="list-panel" key={r.id}>
          <h2>{r.salle}</h2><p>{r.batiment}</p><p>{periodLabel(r.debut, r.fin)}</p>
          <p><span className={"status " + r.statut}>{reservationStatus[r.statut]}</span></p>
          {r.motif && <p>{r.motif}</p>}
        </li>)}</ul>
      </>}
    </>}
  </section>;
}
