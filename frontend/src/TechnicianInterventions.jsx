import { useEffect, useState } from "react";
import { api } from "./api";
import { equipment } from "./roomEquipment";
import { campusDateTime, incidentPriorities, incidentStatus, incidentTypes } from "./incidentLabels";

/** SC-51 : « Mes interventions » — le technicien commence puis résout les incidents qui lui sont assignés. */
export default function TechnicianInterventions({ token, endSession }) {
  const [items, setItems] = useState(null);
  const [revision, setRevision] = useState(0);
  const [resolving, setResolving] = useState(null);
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [history, setHistory] = useState({});

  useEffect(() => {
    const controller = new AbortController();
    api("/technicien/interventions", { token, signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setItems(data); })
      .catch(err => {
        if (controller.signal.aborted) return;
        if (err.status === 401 || err.status === 403) endSession("Votre session a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => controller.abort();
  }, [token, revision, endSession]);

  async function act(request, message) {
    setBusy(true);
    setError("");
    try {
      await request();
      setNotice(message);
      setResolving(null);
      setNote("");
      setRevision(n => n + 1);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  async function toggleHistory(id) {
    if (history[id]) { setHistory(h => ({ ...h, [id]: undefined })); return; }
    try {
      const entries = await api("/technicien/interventions/" + id + "/historique", { token });
      setHistory(h => ({ ...h, [id]: entries }));
    } catch (err) { setError(err.message); }
  }

  const open = items?.filter(i => i.statut === "SIGNALE" || i.statut === "EN_COURS") ?? [];
  const closed = items?.filter(i => i.statut !== "SIGNALE" && i.statut !== "EN_COURS") ?? [];

  const card = i => <li className="list-panel" key={i.id}>
    <p className="home-space">{i.reference} · signalé le {campusDateTime(i.dateDeclaration)}</p>
    <h2>{i.salle}</h2>
    <p>{i.batiment}</p>
    <p>{incidentTypes[i.type]}{i.equipement && " · " + (equipment[i.equipement] || i.equipement)}
      {" · Priorité : "}{incidentPriorities[i.priorite]}</p>
    <p><span className={"status incident-" + i.statut}>{incidentStatus[i.statut]}</span></p>
    <p>{i.description}</p>
    {i.motif && <p><strong>Intervention : </strong>{i.motif}</p>}
    {resolving === i.id ? <form className="confirm-action" onSubmit={e => {
      e.preventDefault();
      act(() => api("/technicien/interventions/" + i.id + "/resolution", { method: "POST", token, body: { note } }),
        i.reference + " déclaré résolu. Le déclarant est prévenu.");
    }}>
      <label>Ce qui a été fait (communiqué au déclarant)
        <textarea required maxLength={500} rows={3} value={note} placeholder="Ex. : lampe du vidéoprojecteur remplacée."
          onChange={e => setNote(e.target.value)} /></label>
      <div className="action-group">
        <button className="primary" disabled={busy}>Confirmer la résolution</button>
        <button type="button" className="secondary" disabled={busy} onClick={() => setResolving(null)}>Annuler</button>
      </div>
    </form> : <div className="action-group">
      {i.statut === "SIGNALE" && <button className="primary" disabled={busy}
        onClick={() => act(() => api("/technicien/interventions/" + i.id + "/prise-en-charge", { method: "POST", token }),
          "Intervention " + i.reference + " commencée.")}>Commencer l’intervention</button>}
      {i.statut === "EN_COURS" && <button className="primary" disabled={busy}
        onClick={() => { setResolving(i.id); setNote(""); }}>Déclarer résolu</button>}
      <button className="secondary" onClick={() => toggleHistory(i.id)}>
        {history[i.id] ? "Masquer l’historique" : "Historique"}</button>
    </div>}
    {history[i.id] && <ul className="incident-history">{history[i.id].map((h, n) => <li key={n}>
      {campusDateTime(h.dateAction)} · {incidentStatus[h.statut]}{h.note && " — " + h.note}</li>)}</ul>}
  </li>;

  return <section className="dashboard reservations-page">
    <div className="dash-head"><h1>Mes interventions</h1></div>
    <p className="room-hours">Les plus urgentes d’abord. Commencez l’intervention quand vous la prenez en main, puis
      déclarez-la résolue en décrivant ce qui a été fait : le déclarant est prévenu à chaque étape.</p>
    {notice && <p className="notice" role="status">{notice}</p>}
    {error && <p className="notice error" role="alert">{error}</p>}
    {items === null ? !error && <p>Chargement…</p> : <>
      {open.length === 0 ? <p>Aucune intervention en attente.</p> : <ul className="room-results">{open.map(card)}</ul>}
      {closed.length > 0 && <><h2>Terminées</h2><ul className="room-results">{closed.map(card)}</ul></>}
    </>}
  </section>;
}
