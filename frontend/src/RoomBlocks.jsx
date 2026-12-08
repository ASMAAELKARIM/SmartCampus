import { useEffect, useState } from "react";
import { api } from "./api";
import RoomPeriod from "./RoomPeriod";

const emptyPeriod = { debut: "", fin: "" };

function formatDate(value) {
  const [date, time] = value.split("T");
  return date.split("-").reverse().join("/") + " à " + time.slice(0, 5);
}

export default function RoomBlocks({ roomId, token, endSession, onChange }) {
  const path = "/admin/salles/" + roomId + "/blocages";
  const [blocks, setBlocks] = useState(null);
  const [revision, setRevision] = useState(0);
  const [period, setPeriod] = useState(emptyPeriod);
  const [motif, setMotif] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [editing, setEditing] = useState(false);
  const [confirmId, setConfirmId] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    setBlocks(null);
    setError("");
    api(path, { token, signal: controller.signal })
      .then((data) => { if (!controller.signal.aborted) setBlocks(data); })
      .catch((err) => {
        if (controller.signal.aborted) return;
        if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => controller.abort();
  }, [path, token, revision, endSession]);

  async function save(id) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      if (id != null) {
        await api(path + "/" + id, { token, method: "DELETE" });
        setConfirmId(null);
        setNotice("Blocage levé.");
      } else {
        await api(path, { token, method: "POST", body: { ...period, motif: motif.trim() } });
        setEditing(false);
        setPeriod(emptyPeriod);
        setMotif("");
        setNotice("Créneau bloqué.");
      }
      setRevision((n) => n + 1);
      onChange();
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }
  return (
    <section className="room-blocks" aria-label="Blocages de la salle">
      <h3>Blocages en cours et à venir</h3>
      {blocks === null && !error && <p role="status">Chargement…</p>}
      {blocks?.length === 0 && <p>Aucun blocage en cours ou prévu.</p>}
      {blocks?.length > 0 && <ul>{blocks.map((block) => (
        <li key={block.id}>
          <strong>{block.motif}</strong>
          <div>{block.fin ? <>Du {formatDate(block.debut)} au {formatDate(block.fin)}</>
            : <>Depuis le {formatDate(block.debut)}, jusqu’à réparation</>}</div>
          {confirmId === block.id ? <div className="action-group">
            <button className="secondary" disabled={busy} onClick={() => save(block.id)}>Confirmer la levée</button>
            <button className="link-btn" disabled={busy} onClick={() => setConfirmId(null)}>Annuler</button>
          </div> : <button className="link-btn" disabled={busy} onClick={() => setConfirmId(block.id)}>Lever le blocage</button>}
        </li>
      ))}</ul>}
      {editing ? <form onSubmit={(e) => { e.preventDefault(); save(null); }}>
        <RoomPeriod required value={period} onChange={setPeriod} />
        <label>Motif du blocage<input required maxLength={300} value={motif} onChange={(e) => setMotif(e.target.value)} /></label>
        <div className="action-group">
          <button className="primary" disabled={busy}>Enregistrer le blocage</button>
          <button type="button" className="secondary" disabled={busy} onClick={() => setEditing(false)}>Annuler</button>
        </div>
      </form> : <button className="secondary" onClick={() => setEditing(true)}>Bloquer un créneau</button>}
      {error && <p className="notice error" role="alert">{error}</p>}
      {error && blocks === null && <button className="link-btn" onClick={() => setRevision((n) => n + 1)}>Réessayer</button>}
      {notice && <p role="status">{notice}</p>}
    </section>
  );
}
