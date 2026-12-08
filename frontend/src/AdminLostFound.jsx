import { useEffect, useState } from "react";
import { api } from "./api";
import ObjetPhoto from "./ObjetPhoto";
import { campusDateTime } from "./incidentLabels";
import { dayLabel, demandeStatus, objetCategories, objetStatus, objetTypes } from "./lostLabels";

/** SC-40 : le bureau de l'administration vérifie les demandes, remet les objets et modère les annonces. */
export default function AdminLostFound({ token, endSession }) {
  const [claims, setClaims] = useState(null);
  const [ads, setAds] = useState(null);
  const [filter, setFilter] = useState("");
  const [revision, setRevision] = useState(0);
  const [decision, setDecision] = useState(null);
  const [history, setHistory] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  function fail(err) {
    if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
    else setError(err.message);
  }

  useEffect(() => {
    const controller = new AbortController();
    const options = { token, signal: controller.signal };
    setClaims(null);
    setAds(null);
    Promise.all([api("/admin/objets/demandes", options), api("/admin/objets" + (filter ? "?statut=" + filter : ""), options)])
      .then(([c, a]) => { if (!controller.signal.aborted) { setClaims(c); setAds(a); } })
      .catch(err => { if (!controller.signal.aborted) fail(err); });
    return () => controller.abort();
  }, [token, filter, revision]); // eslint-disable-line react-hooks/exhaustive-deps

  async function act(request, message) {
    setBusy(true);
    setError("");
    try { await request(); setNotice(message); setDecision(null); setRevision(n => n + 1); }
    catch (err) { fail(err); }
    finally { setBusy(false); }
  }

  function confirm(event) {
    event.preventDefault();
    const { kind, id, ref, note } = decision;
    if (kind === "refuse") {
      act(() => api("/admin/objets/demandes/" + id + "/refus", { method: "POST", token, body: { note } }),
        ref + " · demande refusée, le demandeur est prévenu.");
    } else {
      act(() => api("/admin/objets/" + id + "/cloture", { method: "POST", token, body: { note } }),
        ref + " · annonce clôturée, l’auteur est prévenu.");
    }
  }

  async function showHistory(o) {
    if (history?.id === o.id) { setHistory(null); return; }
    try { setHistory({ id: o.id, reference: o.reference, entries: await api("/admin/objets/" + o.id + "/historique", { token }) }); }
    catch (err) { fail(err); }
  }

  return <div className="list-panel">
    <div className="list-head">
      <h2>Objets perdus et trouvés</h2>
      <button className="secondary" disabled={busy} onClick={() => { setDecision(null); setRevision(n => n + 1); }}>Actualiser</button>
    </div>
    <p className="room-hours">Comparez la description du demandeur au détail caché saisi par la personne qui a trouvé
      l’objet. Si elle correspond, acceptez : le demandeur vient au bureau avec sa carte, puis confirmez la remise.</p>
    {notice && <p role="status" className="notice">{notice}</p>}
    {error && <p role="alert" className="notice error">{error}</p>}

    {decision && <form className="confirm-action" onSubmit={confirm} aria-label="Confirmer la décision">
      <p><strong>{decision.kind === "refuse" ? "Refuser la demande" : "Clôturer l’annonce"}</strong> · {decision.ref}</p>
      <label>Motif communiqué par e-mail
        <input required maxLength={500} value={decision.note} onChange={e => setDecision({ ...decision, note: e.target.value })} />
      </label>
      <div className="action-group">
        <button className="primary" disabled={busy}>Confirmer</button>
        <button type="button" className="secondary" disabled={busy} onClick={() => setDecision(null)}>Annuler</button>
      </div>
    </form>}

    <h2>Demandes de restitution</h2>
    {claims === null ? !error && <p role="status">Chargement…</p>
      : claims.length === 0 ? <p className="empty">Aucune demande à traiter.</p>
      : <ul className="room-results">{claims.map(d => <li className="list-panel" key={d.id}>
        {d.objet.photo && <ObjetPhoto id={d.objet.id} token={token} alt={d.objet.titre} />}
        <p className="home-space">{d.objet.reference} · demande du {campusDateTime(d.dateDemande)}</p>
        <h2>{d.objet.titre}</h2>
        <p>{objetCategories[d.objet.categorie]} · {d.objet.lieu} · trouvé le {dayLabel(d.objet.date)}</p>
        <p><span className={"status " + (d.statut === "ACCEPTEE" ? "CONFIRMEE" : "EN_ATTENTE")}>{demandeStatus[d.statut]}</span></p>
        <div className="objet-compare">
          <div><h3>Détail caché (déclarant)</h3><p>{d.detailCache}</p></div>
          <div><h3>Description de {d.demandeur || d.demandeurEmail}</h3><p>{d.preuve}</p><small>{d.demandeurEmail}</small></div>
        </div>
        <div className="action-group">
          {d.statut === "EN_ATTENTE" ? <>
            <button className="primary" disabled={busy} onClick={() => act(
              () => api("/admin/objets/demandes/" + d.id + "/acceptation", { method: "POST", token }),
              d.objet.reference + " · demande acceptée : " + d.demandeurEmail + " est invité à venir au bureau.")}>
              Accepter</button>
            <button disabled={busy} onClick={() => setDecision({ kind: "refuse", id: d.id, ref: d.objet.reference, note: "" })}>
              Refuser</button>
          </> : <>
            <button className="primary" disabled={busy} onClick={() => act(
              () => api("/admin/objets/demandes/" + d.id + "/restitution", { method: "POST", token }),
              d.objet.reference + " · objet remis à " + d.demandeurEmail + ".")}>
              Remis au propriétaire (carte vérifiée)</button>
            <button disabled={busy} onClick={() => setDecision({ kind: "refuse", id: d.id, ref: d.objet.reference,
              note: "Le demandeur ne s’est pas présenté ou sa carte ne correspond pas." })}>Annuler l’acceptation</button>
          </>}
        </div>
      </li>)}</ul>}

    <h2>Annonces</h2>
    <form className="filters" onSubmit={e => e.preventDefault()}>
      <label>Statut
        <select value={filter} onChange={e => { setFilter(e.target.value); setDecision(null); }}>
          <option value="">Actives (ouvertes et en vérification)</option>
          {Object.entries(objetStatus).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
      </label>
    </form>
    {ads === null ? !error && <p role="status">Chargement…</p>
      : ads.length === 0 ? <p className="empty">Aucune annonce.</p>
      : <div className="scroll"><table>
        <thead><tr><th>Annonce</th><th>Objet</th><th>Lieu</th><th>Statut</th><th>Décision</th></tr></thead>
        <tbody>{ads.map(({ objet: o, auteur, detailCache, demandesEnAttente }) => <tr key={o.id}>
          <td>{o.reference}<br /><small>{dayLabel(o.date)}</small></td>
          <td><span className={"status objet-" + o.type}>{objetTypes[o.type]}</span> {o.titre}
            <br /><small>{objetCategories[o.categorie]} · par {auteur}</small>
            {detailCache && <><br /><small>Détail caché : {detailCache}</small></>}</td>
          <td>{o.lieu}{o.salle && " · " + o.salle}</td>
          <td><span className={"status objet-" + o.statut}>{objetStatus[o.statut]}</span>
            {demandesEnAttente > 0 && <><br /><small>{demandesEnAttente} demande(s) en attente</small></>}</td>
          <td><div className="action-group">
            {o.statut === "OUVERT" && <button disabled={busy}
              onClick={() => setDecision({ kind: "close", id: o.id, ref: o.reference, note: "" })}>Clôturer</button>}
            <button disabled={busy} onClick={() => showHistory(o)}>{history?.id === o.id ? "Masquer" : "Historique"}</button>
          </div></td>
        </tr>)}</tbody>
      </table></div>}
    {history && <div className="confirm-action">
      <p><strong>Historique · {history.reference}</strong></p>
      <ul className="incident-history">{history.entries.map((h, n) => <li key={n}>
        {campusDateTime(h.dateAction)} · {objetStatus[h.statut]} · {h.auteur}{h.note && " — " + h.note}</li>)}</ul>
    </div>}
  </div>;
}
