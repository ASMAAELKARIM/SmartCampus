import { useEffect, useState } from "react";
import { api } from "./api";
import { equipment } from "./roomEquipment";
import { campusDateTime, incidentPriorities, incidentStatus, incidentTypes } from "./incidentLabels";

const emptyForm = { salleId: "", type: "EQUIPEMENT", equipement: "", priorite: "MOYEN", description: "" };

/** SC-41 : signaler un incident et suivre « Mes signalements ». */
export default function MyIncidents({ token, endSession, initialRoomId }) {
  const [items, setItems] = useState(null);
  const [rooms, setRooms] = useState([]);
  const [form, setForm] = useState({ ...emptyForm, salleId: initialRoomId ? String(initialRoomId) : "" });
  const [revision, setRevision] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [history, setHistory] = useState({});

  useEffect(() => {
    const controller = new AbortController();
    const options = { token, signal: controller.signal };
    Promise.all([api("/incidents", options), api("/salles", options)])
      .then(([mine, catalog]) => {
        if (!controller.signal.aborted) { setItems(mine); setRooms(catalog); }
      })
      .catch(err => {
        if (controller.signal.aborted) return;
        if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => controller.abort();
  }, [token, revision, endSession]);

  const room = rooms.find(r => String(r.id) === form.salleId);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const reply = await api("/incidents", {
        method: "POST", token,
        body: { ...form, salleId: Number(form.salleId), equipement: form.equipement || null },
      });
      const ref = reply.incident.reference;
      setNotice(reply.doublon
        ? "Ce problème est déjà signalé (" + ref + ") et sera traité : inutile de le signaler à nouveau."
        : "Signalement " + ref + " enregistré. Vous recevrez un e-mail à chaque étape.");
      if (!reply.doublon) setForm({ ...emptyForm, salleId: form.salleId });
      setRevision(n => n + 1);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  async function toggleHistory(id) {
    if (history[id]) { setHistory(h => ({ ...h, [id]: undefined })); return; }
    try {
      const entries = await api("/incidents/" + id + "/historique", { token });
      setHistory(h => ({ ...h, [id]: entries }));
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    }
  }

  return <section className="dashboard reservations-page">
    <div className="dash-head"><h1>Signalements</h1></div>
    <p className="room-hours">Une panne, un équipement abîmé ou un problème dans une salle ? Signalez-le : un administrateur
      le confie à un technicien et vous êtes prévenu à chaque étape.</p>
    {notice && <p className="notice" role="status">{notice}</p>}
    {error && <p className="notice error" role="alert">{error}</p>}

    <form className="card incident-form" onSubmit={submit} onChange={() => setError("")}>
      <h2>Signaler un incident</h2>
      <div className="pair">
        <label>Salle
          <select required value={form.salleId}
            onChange={e => setForm({ ...form, salleId: e.target.value, equipement: "" })}>
            <option value="">Choisir une salle</option>
            {rooms.map(r => <option key={r.id} value={r.id}>{r.nom}{r.batiment && " · " + r.batiment}</option>)}
          </select>
        </label>
        <label>Type d’incident
          <select required value={form.type} onChange={e => setForm({ ...form, type: e.target.value })}>
            {Object.entries(incidentTypes).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </select>
        </label>
      </div>
      <div className="pair">
        <label>Équipement concerné (facultatif)
          <select value={form.equipement} disabled={!room} onChange={e => setForm({ ...form, equipement: e.target.value })}>
            <option value="">Aucun en particulier</option>
            {room?.equipements.map(key => <option key={key} value={key}>{equipment[key] || key}</option>)}
          </select>
        </label>
        <label>Priorité proposée
          <select required value={form.priorite} onChange={e => setForm({ ...form, priorite: e.target.value })}>
            {Object.entries(incidentPriorities).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </select>
        </label>
      </div>
      <label>Description
        <textarea required minLength={10} maxLength={1000} rows={4} value={form.description}
          placeholder="Ex. : le vidéoprojecteur ne s’allume plus depuis ce matin."
          onChange={e => setForm({ ...form, description: e.target.value })} />
      </label>
      <div className="action-group"><button className="primary" disabled={busy}>
        {busy ? "Envoi…" : "Envoyer le signalement"}</button></div>
    </form>

    <h2>Mes signalements</h2>
    {items === null ? !error && <p>Chargement…</p> : items.length === 0 ? <p>Aucun signalement pour l’instant.</p> :
      <ul className="room-results">{items.map(i => <li className="list-panel" key={i.id}>
        <p className="home-space">{i.reference} · {campusDateTime(i.dateDeclaration)}</p>
        <h2>{i.salle}</h2>
        <p>{i.batiment}</p>
        <p>{incidentTypes[i.type]}{i.equipement && " · " + (equipment[i.equipement] || i.equipement)}
          {" · Priorité : "}{incidentPriorities[i.priorite]}</p>
        <p><span className={"status incident-" + i.statut}>{incidentStatus[i.statut]}</span></p>
        <p>{i.description}</p>
        {i.motif && <p><strong>{i.statut === "REJETE" ? "Motif : " : "Intervention : "}</strong>{i.motif}</p>}
        <button className="link-btn" onClick={() => toggleHistory(i.id)}>
          {history[i.id] ? "Masquer l’historique" : "Voir l’historique"}</button>
        {history[i.id] && <ul className="incident-history">{history[i.id].map((h, n) => <li key={n}>
          {campusDateTime(h.dateAction)} · {incidentStatus[h.statut]}{h.note && " — " + h.note}</li>)}</ul>}
      </li>)}</ul>}
  </section>;
}
