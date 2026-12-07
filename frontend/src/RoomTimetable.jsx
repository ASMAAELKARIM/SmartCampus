import { useEffect, useState } from "react";
import { api } from "./api";

export function periodLabel(debut, fin) {
  const [date, start] = debut.split("T");
  return date.split("-").reverse().join("/") + " de " + start.slice(0, 5) + " à " + fin.split("T")[1].slice(0, 5);
}

const labels = {
  LIBRE: "Libre",
  RESERVE_ETUDIANT: "Réservé · étudiant",
  RESERVE_ENSEIGNANT: "Réservé · enseignant",
  BLOQUE: "Bloqué",
};

export function campusToday() {
  const parts = new Intl.DateTimeFormat("en", {
    timeZone: "Africa/Casablanca", year: "numeric", month: "2-digit", day: "2-digit",
  }).formatToParts(new Date());
  const part = name => parts.find(item => item.type === name).value;
  return [part("year"), part("month"), part("day")].join("-");
}

/** Date et heure du campus au format "AAAA-MM-JJTHH:MM", comparable aux créneaux de l'API. */
export function campusNow() {
  const parts = new Intl.DateTimeFormat("en", {
    timeZone: "Africa/Casablanca", year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", hourCycle: "h23",
  }).formatToParts(new Date());
  const part = name => parts.find(item => item.type === name).value;
  return [part("year"), part("month"), part("day")].join("-") + "T" + part("hour") + ":" + part("minute");
}

export default function RoomTimetable({ roomId, date, setDate, token, revision, endSession }) {
  const [result, setResult] = useState(null);
  const path = "/salles/" + roomId + "/emploi-du-temps?date=" + date;
  const current = result?.path === path ? result : null;
  useEffect(() => {
    if (!date) return;
    let controller;
    function refresh() {
      controller?.abort();
      controller = new AbortController();
      const { signal } = controller;
      api(path, { token, signal }).then(slots => {
        if (!signal.aborted) setResult({ path, slots });
      }).catch(err => {
        if (signal.aborted) return;
        if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
        else setResult({ path, error: err.message });
      });
    }
    refresh();
    const timer = setInterval(refresh, 15000);
    window.addEventListener("focus", refresh);
    return () => { controller?.abort(); clearInterval(timer); window.removeEventListener("focus", refresh); };
  }, [date, path, revision, token, endSession]);

  return <section className="room-timetable" aria-labelledby="schedule-title">
    <h3 id="schedule-title">Emploi du temps de la salle</h3>
    {setDate && <label>Jour du planning<input type="date" value={date} onChange={e => setDate(e.target.value)} /></label>}
    {date && (!current ? <p>Chargement…</p> : current.error ? <p role="alert">{current.error}</p> :
      <table><caption>Créneaux en heure du campus</caption>
        <thead><tr><th scope="col">Horaire</th><th scope="col">Occupation</th></tr></thead>
        <tbody>{current.slots.map(slot => <tr key={slot.debut}>
          <td>{slot.debut.slice(11, 16)} – {slot.fin.slice(11, 16)}</td>
          <td><span className={"slot-state " + slot.etat.toLowerCase()}>{labels[slot.etat]}</span></td>
        </tr>)}</tbody>
      </table>)}
  </section>;
}
