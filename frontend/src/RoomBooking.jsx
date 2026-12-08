import { useState } from "react";
import { api } from "./api";
import { periodError } from "./RoomPeriod";
import { incidentWarning } from "./incidentLabels";
import RoomTimetable, { campusToday, periodLabel } from "./RoomTimetable";

const clockTime = "([01]?[0-9]|2[0-3]):[0-5][0-9]";
const validTime = new RegExp("^" + clockTime + "$");

function campusDateTime(date, time) {
  return date && validTime.test(time) ? date + "T" + time.padStart(5, "0") : "";
}

// SC-34 : ce que deviendra chaque date d'une série.
const occurrenceLabels = {
  LIBRE: "Libre · sera confirmée",
  PRIORITAIRE: "Priorité enseignant",
  VALIDATION: "Sur validation",
  INDISPONIBLE: "Indisponible · ignorée",
};
const occurrenceClass = { LIBRE: "CONFIRMEE", PRIORITAIRE: "EN_ATTENTE", VALIDATION: "EN_ATTENTE", INDISPONIBLE: "REFUSEE" };

export default function RoomBooking({ room, rooms, reservationId, period, token, endSession, done, cancel, teacher }) {
  const [roomId, setRoomId] = useState(room.id);
  const [date, setDate] = useState(() => period.debut.slice(0, 10) || campusToday());
  const [scheduleRevision, setScheduleRevision] = useState(0);
  const [start, setStart] = useState(period.debut.slice(11, 16));
  const [end, setEnd] = useState(period.fin.slice(11, 16));
  const debut = campusDateTime(date, start);
  const fin = campusDateTime(date, end);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  // Réservation récurrente : réservée aux enseignants, à la création seulement.
  const canRepeat = teacher && !reservationId;
  const [repeat, setRepeat] = useState(false);
  const [until, setUntil] = useState("");
  const [every, setEvery] = useState("1");
  const [preview, setPreview] = useState(null);
  const bookable = preview?.filter(o => o.etat !== "INDISPONIBLE").length ?? 0;

  function seriesBody() {
    return {
      salleId: roomId, dateDebut: date, dateFin: until,
      heureDebut: start.padStart(5, "0"), heureFin: end.padStart(5, "0"), intervalleSemaines: Number(every),
    };
  }

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      if (canRepeat && repeat && !preview) {
        setPreview(await api("/reservations/series/apercu", { method: "POST", token, body: seriesBody() }));
      } else if (canRepeat && repeat) {
        const result = await api("/reservations/series", { method: "POST", token, body: seriesBody() });
        done(result.reservees[0], result);
      } else {
        const path = reservationId ? "/reservations/" + reservationId : "/reservations";
        const booking = await api(path, {
          method: reservationId ? "PUT" : "POST", token, body: { salleId: roomId, debut, fin },
        });
        done(booking);
      }
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else {
        setError(err.message);
        if (err.status === 409) {
          setScheduleRevision(n => n + 1);
          setPreview(null);
        }
      }
    } finally {
      setBusy(false);
    }
  }

  const label = busy ? "Enregistrement…"
    : reservationId ? "Enregistrer la modification"
    : repeat && canRepeat ? (preview ? "Réserver " + bookable + " date(s)" : "Voir les dates")
    : "Confirmer la réservation";

  return <section className="card">
    <h2>{reservationId ? "Modifier ma réservation" : "Réserver " + room.nom}</h2>
    {/* Toute modification invalide l'aperçu : il faut le recalculer avant de réserver. */}
    <form onSubmit={submit} onChange={() => { setError(""); setPreview(null); }}>
      <fieldset className="room-period" disabled={busy}>
        <legend>Créneau · heure du campus</legend>
        {rooms && <label>Salle<select value={roomId} onChange={e => setRoomId(Number(e.target.value))}>
          {rooms.map(r => <option key={r.id} value={r.id}>{r.nom}{r.batiment && " · " + r.batiment}</option>)}
        </select></label>}
        <p className="room-hours">Salles réservables de 8 h à 12 h et de 14 h à 18 h. Saisissez les heures au format 24 h.</p>
        <label>{repeat && canRepeat ? "Première séance" : "Date de réservation"}<input type="date" name="date" value={date} required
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
        {canRepeat && <label className="checkbox">
          <input type="checkbox" checked={repeat} onChange={e => setRepeat(e.target.checked)} /> Répéter ce créneau chaque semaine
        </label>}
        {canRepeat && repeat && <div className="pair">
          <label>Dernière séance au plus tard le<input type="date" name="until" value={until} required min={date || undefined}
            onChange={e => setUntil(e.target.value)} /></label>
          <label>Fréquence<select value={every} onChange={e => setEvery(e.target.value)}>
            <option value="1">Chaque semaine</option>
            <option value="2">Toutes les 2 semaines</option>
            <option value="3">Toutes les 3 semaines</option>
            <option value="4">Toutes les 4 semaines</option>
          </select></label>
        </div>}
      </fieldset>
      {canRepeat && repeat && preview && <div className="list-panel" aria-live="polite">
        <h3>Aperçu de la série</h3>
        <p className="room-hours">Chaque date est contrôlée comme une réservation simple. Seules les dates disponibles seront réservées.</p>
        <ul className="series-preview">{preview.map(o => <li key={o.debut}>
          <span>{periodLabel(o.debut, o.fin)}</span>
          <span className={"status " + occurrenceClass[o.etat]}>{occurrenceLabels[o.etat]}</span>
          {o.motif && <small>{o.motif}</small>}
        </li>)}</ul>
        {bookable === 0 && <p className="notice error" role="alert">Aucune date n’est disponible : modifiez le créneau ou la période.</p>}
      </div>}
      {date && <RoomTimetable roomId={roomId} date={date} token={token}
        revision={scheduleRevision} endSession={endSession} />}
      {!!room.incidents?.length && <p className="notice error" role="status">
        Attention : {room.incidents.map(incidentWarning).join(" ; ")}. Vérifiez que cela ne gêne pas votre activité.</p>}
      {room.validationRequise &&
        <p>Cette salle est soumise à validation : votre demande sera examinée par un administrateur.</p>}
      {room.prioriteEnseignantRequise && debut === period.debut && fin === period.fin &&
        <p>Cette réservation remplacera les réservations étudiantes sur ce créneau. Les étudiants concernés seront prévenus par e-mail.</p>}
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="action-group">
        <button className="primary" disabled={busy || (repeat && canRepeat && preview !== null && bookable === 0)}>{label}</button>
        <button type="button" className="secondary" disabled={busy} onClick={cancel}>{reservationId ? "Retour à mes réservations" : "Retour au catalogue"}</button>
      </div>
    </form>
  </section>;
}
