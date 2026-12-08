import { useEffect, useState } from "react";
import { api } from "./api";
import { equipment } from "./roomEquipment";
import { campusDateTime, incidentPriorities, incidentStatus, incidentTypes } from "./incidentLabels";
import { periodLabel } from "./RoomTimetable";

/** SC-42 : l'administrateur trie, assigne, rejette et suit les incidents. */
export default function AdminIncidents({ token, endSession }) {
  const [filter, setFilter] = useState("");
  const [rows, setRows] = useState(null);
  const [technicians, setTechnicians] = useState([]);
  const [revision, setRevision] = useState(0);
  const [decision, setDecision] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [history, setHistory] = useState(null);

  useEffect(() => {
    const aborter = new AbortController();
    const options = { token, signal: aborter.signal };
    setRows(null);
    setError("");
    Promise.all([api("/admin/incidents" + (filter ? "?statut=" + filter : ""), options), api("/admin/techniciens", options)])
      .then(([data, techs]) => { if (!aborter.signal.aborted) { setRows(data); setTechnicians(techs); } })
      .catch(err => {
        if (aborter.signal.aborted) return;
        if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => aborter.abort();
  }, [filter, revision, token, endSession]);

  async function choose(row, action) {
    setDecision({ row, action, technicienId: technicians.find(t => t.email === row.technicien)?.id ?? "",
      priorite: row.priorite, note: "", affected: null });
    setNotice("");
    setError("");
    // SC-43 : l'administrateur voit les réservations touchées avant de confirmer le blocage.
    if (action === "block") {
      try {
        const affected = await api("/admin/incidents/" + row.id + "/blocage", { token });
        setDecision(d => d && d.row.id === row.id ? { ...d, affected } : d);
      } catch (err) {
        if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
        else { setError(err.message); setDecision(null); }
      }
    }
  }

  async function reopen(row) {
    setBusy(true);
    setError("");
    try {
      const updated = await api("/admin/incidents/" + row.id + "/reouverture", { method: "POST", token });
      setNotice(updated.reference + " · salle " + updated.salle + " rouverte : elle est de nouveau réservable.");
      setRevision(n => n + 1);
    } catch (err) {
      if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  async function confirm(event) {
    event.preventDefault();
    const { row, action } = decision;
    setBusy(true);
    try {
      const updated = action === "assign"
        ? await api("/admin/incidents/" + row.id + "/assignation", { method: "PUT", token,
            body: { technicienId: Number(decision.technicienId), priorite: decision.priorite } })
        : action === "block"
        ? await api("/admin/incidents/" + row.id + "/blocage", { method: "POST", token })
        : await api("/admin/incidents/" + row.id + "/rejet", { method: "POST", token, body: { note: decision.note } });
      setNotice(updated.reference + " · " + (action === "assign" ? "assigné à " + updated.technicien
        : action === "block" ? "salle " + updated.salle + " bloquée jusqu’à réparation"
          + (decision.affected?.length ? " ; " + decision.affected.length + " réservation(s) annulée(s), titulaires prévenus" : "")
        : incidentStatus[updated.statut]));
      setDecision(null);
      setRevision(n => n + 1);
    } catch (err) {
      if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  async function showHistory(row) {
    if (history?.id === row.id) { setHistory(null); return; }
    try {
      setHistory({ id: row.id, reference: row.reference, entries: await api("/admin/incidents/" + row.id + "/historique", { token }) });
    } catch (err) {
      if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
      else setError(err.message);
    }
  }

  return <div className="list-panel">
    <div className="list-head">
      <h2>Incidents</h2>
      <button className="secondary" disabled={busy} onClick={() => { setDecision(null); setRevision(n => n + 1); }}>Actualiser</button>
    </div>
    <p className="room-hours">Les plus urgents d’abord. Confirmez la priorité et assignez un technicien, ou rejetez un
      signalement (doublon, faux problème) en indiquant le motif au déclarant. Pour un incident critique, bloquez la
      salle : elle reste indisponible jusqu’à ce que vous la rouvriez.</p>
    {rows?.some(r => r.priorite === "CRITIQUE" && !r.salleBloquee && (r.statut === "SIGNALE" || r.statut === "EN_COURS")) &&
      <p className="notice error" role="status">Un incident critique est ouvert : pensez à bloquer la salle concernée.</p>}
    <form className="filters" onSubmit={e => e.preventDefault()}>
      <label>Statut
        <select value={filter} onChange={e => { setFilter(e.target.value); setDecision(null); }}>
          <option value="">Ouverts (signalés et en cours)</option>
          {Object.entries(incidentStatus).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </select>
      </label>
    </form>
    {notice && <p role="status" className="notice">{notice}</p>}
    {error && <p role="alert" className="notice error">{error}</p>}
    {decision && <form className="confirm-action" onSubmit={confirm} aria-label="Confirmer la décision">
      <p><strong>{{ assign: "Assigner", reject: "Rejeter", block: "Bloquer la salle" }[decision.action]}</strong>
        {" · "}{decision.row.reference} · {decision.row.salle}</p>
      {decision.action === "block" ? <>
        <p>La salle sera indisponible dès maintenant et jusqu’à sa réouverture.</p>
        {decision.affected === null ? <p role="status">Recherche des réservations concernées…</p>
          : decision.affected.length === 0 ? <p>Aucune réservation à venir n’est concernée.</p> : <>
          <p>Ces réservations seront annulées ; chaque titulaire reçoit un e-mail avec le motif et des salles libres équivalentes :</p>
          <ul className="incident-history">{decision.affected.map(r => <li key={r.id}>
            {periodLabel(r.debut, r.fin)} · {r.titulaire}</li>)}</ul>
        </>}
      </> : decision.action === "assign" ? <div className="pair">
        <label>Technicien
          <select required value={decision.technicienId} onChange={e => setDecision({ ...decision, technicienId: e.target.value })}>
            <option value="">Choisir un technicien</option>
            {technicians.map(t => <option key={t.id} value={t.id}>{t.email}</option>)}
          </select>
        </label>
        <label>Priorité
          <select required value={decision.priorite} onChange={e => setDecision({ ...decision, priorite: e.target.value })}>
            {Object.entries(incidentPriorities).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </select>
        </label>
      </div> : <label>Motif communiqué au déclarant
        <input required maxLength={500} value={decision.note} onChange={e => setDecision({ ...decision, note: e.target.value })} />
      </label>}
      {decision.action === "assign" && technicians.length === 0 &&
        <p className="notice error">Aucun technicien actif : créez-en un dans « Comptes utilisateurs ».</p>}
      <div className="action-group">
        <button className="primary" disabled={busy || (decision.action === "block" && decision.affected === null)}>
          Confirmer</button>
        <button type="button" className="secondary" disabled={busy} onClick={() => setDecision(null)}>Annuler</button>
      </div>
    </form>}
    {!error && rows === null && <p role="status">Chargement…</p>}
    {rows?.length === 0 && <p className="empty">Aucun incident.</p>}
    {!!rows?.length && <div className="scroll"><table>
      <thead><tr><th>Incident</th><th>Salle</th><th>Problème</th><th>Priorité</th><th>Statut</th><th>Décision</th></tr></thead>
      <tbody>{rows.map(row => <tr key={row.id}>
        <td>{row.reference}<br /><small>{campusDateTime(row.dateDeclaration)}</small></td>
        <td>{row.salle}{row.batiment && " · " + row.batiment}</td>
        <td>{incidentTypes[row.type]}{row.equipement && " · " + (equipment[row.equipement] || row.equipement)}
          <br /><small>{row.description}</small><br /><small>Signalé par {row.declarant}</small></td>
        <td><span className={row.priorite === "CRITIQUE" ? "status REFUSEE" : "status"}>{incidentPriorities[row.priorite]}</span></td>
        <td><span className={"status incident-" + row.statut}>{incidentStatus[row.statut]}</span>
          {row.salleBloquee && <><br /><span className="status REFUSEE">Salle bloquée</span></>}
          {row.technicien && <><br /><small>{row.technicien}</small></>}
          {row.motif && <><br /><small>{row.motif}</small></>}</td>
        <td><div className="action-group">
          {(row.statut === "SIGNALE" || row.statut === "EN_COURS") && <>
            <button disabled={busy} onClick={() => choose(row, "assign")}>{row.technicien ? "Réassigner" : "Assigner"}</button>
            <button disabled={busy} onClick={() => choose(row, "reject")}>Rejeter</button>
            {/* SC-43 : pour un incident critique, l'application propose le blocage (bouton mis en avant). */}
            {!row.salleBloquee && <button className={row.priorite === "CRITIQUE" ? "primary" : undefined} disabled={busy}
              onClick={() => choose(row, "block")}>Bloquer la salle</button>}
          </>}
          {row.salleBloquee && <button className="primary" disabled={busy} onClick={() => reopen(row)}>Rouvrir la salle</button>}
          <button disabled={busy} onClick={() => showHistory(row)}>{history?.id === row.id ? "Masquer" : "Historique"}</button>
        </div></td>
      </tr>)}</tbody>
    </table></div>}
    {history && <div className="confirm-action">
      <p><strong>Historique · {history.reference}</strong></p>
      <ul className="incident-history">{history.entries.map((h, n) => <li key={n}>
        {campusDateTime(h.dateAction)} · {incidentStatus[h.statut]} · {h.auteur}{h.note && " — " + h.note}</li>)}</ul>
    </div>}
  </div>;
}
