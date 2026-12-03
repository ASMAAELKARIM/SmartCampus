import { useState } from "react";
import { api } from "./api";
import { periodError } from "./RoomPeriod";
import RoomTimetable, { campusToday } from "./RoomTimetable";

const clockTime = "([01]?[0-9]|2[0-3]):[0-5][0-9]";
const validTime = new RegExp("^" + clockTime + "$");

function campusDateTime(date, time) {
  return date && validTime.test(time) ? date + "T" + time.padStart(5, "0") : "";
}

export default function RoomBooking({ room, rooms, reservationId, period, token, endSession, done, cancel }) {
  const [roomId, setRoomId] = useState(room.id);
  const [date, setDate] = useState(() => period.debut.slice(0, 10) || campusToday());
  const [scheduleRevision, setScheduleRevision] = useState(0);
  const [start, setStart] = useState(period.debut.slice(11, 16));
  const [end, setEnd] = useState(period.fin.slice(11, 16));
  const debut = campusDateTime(date, start);
  const fin = campusDateTime(date, end);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      const path = reservationId ? "/reservations/" + reservationId : "/reservations";
      const booking = await api(path, {
        method: reservationId ? "PUT" : "POST", token, body: { salleId: roomId, debut, fin },
      });
      done(booking);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else {
        setError(err.message);
        if (err.status === 409) setScheduleRevision(n => n + 1);
      }
    } finally {
      setBusy(false);
    }
  }

  return <section className="card">
    <h2>{reservationId ? "Modifier ma réservation" : "Réserver " + room.nom}</h2>
    <form onSubmit={submit} onChange={() => setError("")}>
      <fieldset className="room-period" disabled={busy}>
        <legend>Créneau · heure du campus</legend>
        {rooms && <label>Salle<select value={roomId} onChange={e => setRoomId(Number(e.target.value))}>
          {rooms.map(r => <option key={r.id} value={r.id}>{r.nom}{r.batiment && " · " + r.batiment}</option>)}
        </select></label>}
        <p className="room-hours">Salles réservables de 8 h à 12 h et de 14 h à 18 h. Saisissez les heures au format 24 h.</p>
        <label>Date de réservation<input type="date" name="date" value={date} required
          onChange={e => setDate(e.target.value)} /></label>
        <div className="pair">
          <label>Heure de début<input type="text" name="debut" value={start} pattern={clockTime}
            required placeholder="10:00" title="Heure sur 24 h, par exemple 10:00"
            onChange={e => setStart(e.target.value)} /></label>
          <label>Heure de fin<input type="text" name="fin" value={end} pattern={clockTime}
            required placeholder="12:00" title="Heure sur 24 h, par exemple 12:00"
            onChange={e => setEnd(e.target.value)}
            ref={input => input?.setCustomValidity(periodError({ debut, fin }, true))} /></label>
        </div>
      </fieldset>
      {date && <RoomTimetable roomId={roomId} date={date} token={token}
        revision={scheduleRevision} endSession={endSession} />}
      {room.prioriteEnseignantRequise && debut === period.debut && fin === period.fin &&
        <p>Cette réservation remplacera les réservations étudiantes sur ce créneau. Les étudiants concernés seront prévenus par e-mail.</p>}
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="action-group">
        <button className="primary" disabled={busy}>{busy ? "Enregistrement…" : reservationId ? "Enregistrer la modification" : "Confirmer la réservation"}</button>
        <button type="button" className="secondary" disabled={busy} onClick={cancel}>{reservationId ? "Retour à mes réservations" : "Retour au catalogue"}</button>
      </div>
    </form>
  </section>;
}
