import { useEffect, useState } from "react";
import { api } from "./api";
import { periodLabel } from "./RoomTimetable";
import { reservationStatus } from "./reservationStatus";

const profiles = { STUDENT: "Étudiant", TEACHER: "Enseignant" };

/** Supervision des réservations : cas exceptionnels à traiter et annulation motivée. */
export default function AdminReservations({ token, endSession }) {
  const [filter, setFilter] = useState("EN_ATTENTE");
  const [rows, setRows] = useState(null);
  const [revision, setRevision] = useState(0);
  const [decision, setDecision] = useState(null);
  const [motif, setMotif] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    const aborter = new AbortController();
    setRows(null);
    setError("");
    api("/admin/reservations" + (filter ? "?statut=" + filter : ""), { token, signal: aborter.signal })
      .then(data => { if (!aborter.signal.aborted) setRows(data); })
      .catch(err => {
        if (aborter.signal.aborted) return;
        if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => aborter.abort();
  }, [filter, revision, token, endSession]);

  function choose(row, action) {
    setDecision({ row, action });
    setMotif("");
    setNotice("");
    setError("");
  }

  async function confirm(event) {
    event.preventDefault();
    const { row, action } = decision;
    setBusy(true);
    try {
      const updated = await api("/admin/reservations/" + row.id + "/" + action, {
        method: "POST", token, body: action === "approuver" ? undefined : { motif },
      });
      setNotice(updated.salle + " · " + periodLabel(updated.debut, updated.fin) + " · " + reservationStatus[updated.statut]);
      setDecision(null);
      setRevision(n => n + 1);
    } catch (err) {
      if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  const labels = { approuver: "Approuver", refuser: "Refuser", annuler: "Annuler la réservation" };

  return <div className="list-panel">
    <div className="list-head">
      <h2>Réservations à venir</h2>
      <button className="secondary" disabled={busy} onClick={() => { setDecision(null); setRevision(n => n + 1); }}>
        Actualiser</button>
    </div>
    <p className="room-hours">Les réservations ordinaires sont confirmées automatiquement. Seuls les cas
      exceptionnels (salle sensible, quota étudiant dépassé) attendent votre décision.</p>
    <form className="filters" onSubmit={e => e.preventDefault()}>
      <label>Statut
        <select value={filter} onChange={e => { setFilter(e.target.value); setDecision(null); }}>
          <option value="">Tous les statuts</option>
          {Object.entries(reservationStatus).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </select>
      </label>
    </form>
    {notice && <p role="status" className="notice">{notice}</p>}
    {error && <p role="alert" className="notice error">{error}</p>}
    {decision && <form className="confirm-action" onSubmit={confirm} aria-label="Confirmer la décision">
      <p><strong>{labels[decision.action]}</strong> · {decision.row.salle} · {periodLabel(decision.row.debut, decision.row.fin)}
        {" · "}{decision.row.titulaire}</p>
      {decision.action !== "approuver" && <label>Motif communiqué au demandeur
        <input required maxLength={300} value={motif} onChange={e => setMotif(e.target.value)} /></label>}
      <div className="action-group">
        <button className="primary" disabled={busy}>Confirmer</button>
        <button type="button" className="secondary" disabled={busy} onClick={() => setDecision(null)}>Annuler</button>
      </div>
    </form>}
    {!error && rows === null && <p role="status">Chargement…</p>}
    {rows?.length === 0 && <p className="empty">{filter === "EN_ATTENTE" ? "Aucune demande à traiter." : "Aucune réservation."}</p>}
    {!!rows?.length && <div className="scroll"><table>
      <thead><tr><th>Créneau</th><th>Salle</th><th>Demandeur</th><th>Statut</th><th>Décision</th></tr></thead>
      <tbody>{rows.map(row => <tr key={row.id}>
        <td>{periodLabel(row.debut, row.fin)}</td>
        <td>{row.salle}{row.batiment && " · " + row.batiment}{row.serieId && <><br />Série hebdomadaire</>}</td>
        <td>{row.titulaire}<br />{profiles[row.profil] || row.profil}</td>
        <td><span className={"status " + row.statut}>{reservationStatus[row.statut]}</span>
          {row.motif && <><br />{row.motif}</>}</td>
        <td><div className="action-group">
          {row.statut === "EN_ATTENTE" && <>
            <button disabled={busy} onClick={() => choose(row, "approuver")}>Approuver</button>
            <button disabled={busy} onClick={() => choose(row, "refuser")}>Refuser</button>
          </>}
          {row.statut === "CONFIRMEE" && <button disabled={busy} onClick={() => choose(row, "annuler")}>Annuler</button>}
          {!["EN_ATTENTE", "CONFIRMEE"].includes(row.statut) && "—"}
        </div></td>
      </tr>)}</tbody>
    </table></div>}
  </div>;
}
