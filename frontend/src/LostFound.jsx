import { useEffect, useState } from "react";
import { api } from "./api";
import ObjetPhoto from "./ObjetPhoto";
import { campusToday } from "./RoomTimetable";
import { campusDateTime } from "./incidentLabels";
import {
  dayLabel, demandeStatus, objetCategories, objetStatus, objetTypes, photoError, uploadPhoto,
} from "./lostLabels";

const emptyFilters = { type: "", categorie: "", q: "", lieu: "", du: "", au: "" };
const emptyForm = { type: "PERDU", categorie: "", titre: "", description: "", lieu: "", salleId: "", date: "", detailCache: "" };

/** SC-38, SC-39, SC-40, SC-56 : objets perdus et trouvés, côté étudiant et enseignant. */
export default function LostFound({ token, endSession }) {
  const [tab, setTab] = useState("search");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [revision, setRevision] = useState(0);

  function fail(err) {
    if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
    else setError(err.message);
  }
  function show(value) {
    setTab(value);
    setError("");
    setNotice("");
  }

  return <section className="dashboard reservations-page">
    <div className="dash-head"><h1>Objets perdus et trouvés</h1></div>
    <p className="room-hours">Vous avez perdu quelque chose ? Cherchez parmi les objets trouvés ou publiez une annonce.
      Vous avez trouvé un objet ? Déclarez-le, puis déposez-le au bureau de l’administration. Vos coordonnées ne sont
      jamais affichées.</p>
    <div className="tabs" aria-label="Objets perdus et trouvés">
      {[["search", "Rechercher"], ["declare", "Déclarer un objet"], ["mine", "Mes annonces"], ["claims", "Mes demandes"]]
        .map(([key, label]) => <button key={key} aria-pressed={tab === key} onClick={() => show(key)}>{label}</button>)}
    </div>
    {notice && <p className="notice" role="status">{notice}</p>}
    {error && <p className="notice error" role="alert">{error}</p>}
    {tab === "search" && <Search token={token} fail={fail} setNotice={setNotice} setError={setError} revision={revision}
      onChange={() => setRevision(n => n + 1)} />}
    {tab === "declare" && <Declare token={token} fail={fail} setNotice={setNotice} setError={setError}
      onDone={() => setRevision(n => n + 1)} />}
    {tab === "mine" && <Mine token={token} fail={fail} setNotice={setNotice} setError={setError} revision={revision}
      onChange={() => setRevision(n => n + 1)} />}
    {tab === "claims" && <Claims token={token} fail={fail} revision={revision} />}
  </section>;
}

/** Carte publique d'une annonce : jamais l'auteur ni le détail caché. */
function ObjetCard({ o, token, children }) {
  return <li className="list-panel">
    {o.photo && <ObjetPhoto id={o.id} token={token} alt={o.titre} />}
    <p className="home-space">{o.reference} · {dayLabel(o.date)}</p>
    <h2>{o.titre}</h2>
    <p><span className={"status objet-" + o.type}>{objetTypes[o.type]}</span>{" "}
      <span className={"status objet-" + o.statut}>{objetStatus[o.statut]}</span></p>
    <p>{objetCategories[o.categorie]} · {o.lieu}{o.salle && " (salle " + o.salle + ")"}</p>
    <p>{o.description}</p>
    {children}
  </li>;
}

function Search({ token, fail, setNotice, setError, revision, onChange }) {
  const [filters, setFilters] = useState(emptyFilters);
  const [applied, setApplied] = useState(emptyFilters);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [open, setOpen] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    const query = new URLSearchParams(Object.entries({ ...applied, page }).filter(([, v]) => v !== ""));
    setResult(null);
    api("/objets?" + query, { token, signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setResult(data); })
      .catch(err => { if (!controller.signal.aborted) fail(err); });
    return () => controller.abort();
  }, [applied, page, token, revision]); // eslint-disable-line react-hooks/exhaustive-deps

  async function openAd(id) {
    if (open?.objet.id === id) { setOpen(null); return; }
    try { setOpen({ ...(await api("/objets/" + id, { token })), proof: "", claiming: false, finding: false }); }
    catch (err) { fail(err); }
  }

  async function claim(event) {
    event.preventDefault();
    try {
      const reply = await api("/objets/" + open.objet.id + "/demandes", { method: "POST", token, body: { preuve: open.proof } });
      setNotice("Demande envoyée pour " + reply.reference + ". Un administrateur compare votre description à l’objet "
        + "et vous répond par e-mail. Suivi : onglet « Mes demandes ».");
      setOpen(null);
      onChange();
    } catch (err) { fail(err); }
  }

  async function reportFound() {
    try {
      await api("/objets/" + open.objet.id + "/trouve", { method: "POST", token });
      setNotice("Merci ! L’auteur de l’annonce est prévenu. Déposez l’objet au bureau de l’administration en citant la "
        + "référence " + open.objet.reference + ".");
      setOpen(null);
    } catch (err) { fail(err); }
  }

  return <>
    <form className="filters" onSubmit={e => { e.preventDefault(); setError(""); setPage(0); setApplied(filters); }}>
      <label>Type
        <select value={filters.type} onChange={e => setFilters({ ...filters, type: e.target.value })}>
          <option value="">Perdus et trouvés</option>
          {Object.entries(objetTypes).map(([k, v]) => <option key={k} value={k}>{v + "s"}</option>)}
        </select>
      </label>
      <label>Catégorie
        <select value={filters.categorie} onChange={e => setFilters({ ...filters, categorie: e.target.value })}>
          <option value="">Toutes</option>
          {Object.entries(objetCategories).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
      </label>
      <label>Mot-clé
        <input value={filters.q} placeholder="Ex. : téléphone" onChange={e => setFilters({ ...filters, q: e.target.value })} />
      </label>
      <label>Lieu
        <input value={filters.lieu} placeholder="Ex. : bibliothèque" onChange={e => setFilters({ ...filters, lieu: e.target.value })} />
      </label>
      <label>Du
        <input type="date" value={filters.du} max={campusToday()} onChange={e => setFilters({ ...filters, du: e.target.value })} />
      </label>
      <label>Au
        <input type="date" value={filters.au} max={campusToday()} onChange={e => setFilters({ ...filters, au: e.target.value })} />
      </label>
      <button className="primary">Rechercher</button>
    </form>

    {open && <div className="confirm-action" aria-label={"Annonce " + open.objet.reference}>
      <p><strong>{open.objet.titre}</strong> · {open.objet.reference}</p>
      {open.mine ? <p>C’est votre annonce : gérez-la dans « Mes annonces ».</p>
        : open.maDemande && open.maDemande.statut !== "REFUSEE"
          ? <p>Votre demande est <strong>{demandeStatus[open.maDemande.statut].toLowerCase()}</strong> : suivez-la dans « Mes demandes ».</p>
        : open.objet.type === "TROUVE" ? (open.claiming
          ? <form onSubmit={claim}>
              <label>Décrivez votre objet : un détail que seul le propriétaire connaît (couleur de la coque, contenu, marque…)
                <textarea required minLength={10} maxLength={1000} rows={3} value={open.proof}
                  onChange={e => setOpen({ ...open, proof: e.target.value })} />
              </label>
              <p className="room-hours">Votre description reste privée : seuls les administrateurs la lisent.</p>
              <div className="action-group">
                <button className="primary">Envoyer ma demande</button>
                <button type="button" className="secondary" onClick={() => setOpen(null)}>Annuler</button>
              </div>
            </form>
          : <div className="action-group">
              <button className="primary" onClick={() => setOpen({ ...open, claiming: true })}>C’est à moi</button>
              <button type="button" className="secondary" onClick={() => setOpen(null)}>Fermer</button>
            </div>)
        : open.objet.statut === "OUVERT" && (open.finding
          ? <><p>Déposez l’objet au bureau de l’administration. L’auteur de l’annonce sera prévenu par e-mail ;
              vos coordonnées ne lui sont pas transmises.</p>
            <div className="action-group">
              <button className="primary" onClick={reportFound}>Confirmer</button>
              <button type="button" className="secondary" onClick={() => setOpen(null)}>Annuler</button>
            </div></>
          : <div className="action-group">
              <button className="primary" onClick={() => setOpen({ ...open, finding: true })}>Je l’ai trouvé</button>
              <button type="button" className="secondary" onClick={() => setOpen(null)}>Fermer</button>
            </div>)}
    </div>}

    {result === null ? <p role="status">Chargement…</p>
      : result.items.length === 0 ? <p className="empty">Aucune annonce ne correspond à ces critères.</p>
      : <>
        <p className="room-hours">{result.total} annonce{result.total > 1 ? "s" : ""}</p>
        <ul className="room-results">{result.items.map(o => <ObjetCard key={o.id} o={o} token={token}>
          <button className="link-btn" onClick={() => openAd(o.id)}>
            {open?.objet.id === o.id ? "Fermer" : o.type === "TROUVE" ? "C’est à moi ?" : "Je l’ai trouvé ?"}</button>
        </ObjetCard>)}</ul>
        {result.pages > 1 && <div className="action-group">
          <button className="secondary" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Précédent</button>
          <span className="room-hours">Page {page + 1} sur {result.pages}</span>
          <button className="secondary" disabled={page + 1 >= result.pages} onClick={() => setPage(p => p + 1)}>Suivant</button>
        </div>}
      </>}
  </>;
}

function Declare({ token, fail, setNotice, setError, onDone }) {
  const [form, setForm] = useState({ ...emptyForm, date: campusToday() });
  const [file, setFile] = useState(null);
  const [rooms, setRooms] = useState([]);
  const [busy, setBusy] = useState(false);
  const [matches, setMatches] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    api("/salles", { token, signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setRooms(data); })
      .catch(() => {});
    return () => controller.abort();
  }, [token]);

  const found = form.type === "TROUVE";
  const papers = form.categorie === "PAPIERS";

  async function submit(event) {
    event.preventDefault();
    const photoProblem = papers ? "" : photoError(file);
    if (photoProblem) { setError(photoProblem); return; }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const created = await api("/objets", { method: "POST", token, body: {
        ...form, salleId: form.salleId ? Number(form.salleId) : null, detailCache: found ? form.detailCache : null,
      } });
      const ref = created.objet.reference;
      let photoNote = "";
      if (file && !papers) {
        try { await uploadPhoto(created.objet.id, file, token); }
        catch (err) { photoNote = " La photo n’a pas été ajoutée : " + err.message; }
      }
      setNotice((found
        ? "Annonce " + ref + " publiée. Déposez l’objet au bureau de l’administration en citant cette référence."
        : "Annonce " + ref + " publiée. Vous serez prévenu par e-mail si quelqu’un le trouve.") + photoNote);
      // SC-56 : un objet perdu ? On propose tout de suite les objets trouvés qui pourraient correspondre.
      setMatches(found ? null : await api("/objets/" + created.objet.id + "/correspondances", { token }));
      setForm({ ...emptyForm, date: campusToday() });
      setFile(null);
      event.target.reset();
      onDone();
    } catch (err) { fail(err); }
    finally { setBusy(false); }
  }

  return <>
    {matches && <div className="list-panel">
      <h2>Est-ce un de ces objets trouvés ?</h2>
      {matches.length === 0 ? <p>Aucun objet trouvé ne correspond pour l’instant. Revenez consulter « Mes annonces » :
        la liste se met à jour à chaque nouvel objet déposé.</p>
        : <><p className="room-hours">Ouvrez l’onglet « Rechercher » et cliquez sur « C’est à moi ? » pour le réclamer.</p>
          <ul className="room-results">{matches.map(o => <ObjetCard key={o.id} o={o} token={token} />)}</ul></>}
    </div>}
    <form className="card incident-form" onSubmit={submit} onChange={() => setError("")}>
      <h2>Déclarer un objet</h2>
      <div className="pair">
        <label>J’ai…
          <select value={form.type} onChange={e => setForm({ ...form, type: e.target.value })}>
            <option value="PERDU">perdu un objet</option>
            <option value="TROUVE">trouvé un objet</option>
          </select>
        </label>
        <label>Catégorie
          <select required value={form.categorie} onChange={e => setForm({ ...form, categorie: e.target.value })}>
            <option value="">Choisir une catégorie</option>
            {Object.entries(objetCategories).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
      </div>
      <label>Titre
        <input required maxLength={120} value={form.titre} placeholder="Ex. : téléphone noir, trousseau de clés"
          onChange={e => setForm({ ...form, titre: e.target.value })} />
      </label>
      <label>Description visible par tous
        <textarea required minLength={10} maxLength={1000} rows={3} value={form.description}
          placeholder="Ex. : téléphone noir, trouvé sur une table près de la fenêtre."
          onChange={e => setForm({ ...form, description: e.target.value })} />
      </label>
      {found && <label>Détail caché (jamais affiché)
        <textarea required maxLength={500} rows={2} value={form.detailCache}
          placeholder="Ex. : coque bleue avec un autocollant, fond d’écran avec un chat."
          onChange={e => setForm({ ...form, detailCache: e.target.value })} />
        <small>Un signe distinctif que seul le propriétaire connaît : il sert à vérifier les demandes. Ne le mettez pas
          dans la description.</small>
      </label>}
      <div className="pair">
        <label>Lieu
          <input required maxLength={120} value={form.lieu} placeholder="Ex. : cafétéria, parking B"
            onChange={e => setForm({ ...form, lieu: e.target.value })} />
        </label>
        <label>Salle (facultatif)
          <select value={form.salleId} onChange={e => setForm({ ...form, salleId: e.target.value })}>
            <option value="">Hors salle</option>
            {rooms.map(r => <option key={r.id} value={r.id}>{r.nom}{r.batiment && " · " + r.batiment}</option>)}
          </select>
        </label>
      </div>
      <div className="pair">
        <label>{found ? "Trouvé le" : "Perdu le"}
          <input type="date" required max={campusToday()} value={form.date}
            onChange={e => setForm({ ...form, date: e.target.value })} />
        </label>
        {papers ? <p className="room-hours">Pas de photo pour les cartes et papiers : elle exposerait l’identité du propriétaire.</p>
          : <label>Photo (facultatif, 2 Mo max)
            <input type="file" accept="image/jpeg,image/png,image/webp" onChange={e => setFile(e.target.files[0] || null)} />
          </label>}
      </div>
      <div className="action-group"><button className="primary" disabled={busy}>
        {busy ? "Publication…" : "Publier l’annonce"}</button></div>
    </form>
  </>;
}

function Mine({ token, fail, setNotice, setError, revision, onChange }) {
  const [items, setItems] = useState(null);
  const [matches, setMatches] = useState({});
  const [busy, setBusy] = useState(false);
  const [photoVersion, setPhotoVersion] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    api("/objets/mes-annonces", { token, signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setItems(data); })
      .catch(err => { if (!controller.signal.aborted) fail(err); });
    return () => controller.abort();
  }, [token, revision]); // eslint-disable-line react-hooks/exhaustive-deps

  async function run(action, message) {
    setBusy(true);
    setError("");
    try { await action(); setNotice(message); setPhotoVersion(n => n + 1); onChange(); }
    catch (err) { fail(err); }
    finally { setBusy(false); }
  }

  async function toggleMatches(id) {
    if (matches[id]) { setMatches(m => ({ ...m, [id]: undefined })); return; }
    try { const list = await api("/objets/" + id + "/correspondances", { token }); setMatches(m => ({ ...m, [id]: list })); }
    catch (err) { fail(err); }
  }

  if (items === null) return <p role="status">Chargement…</p>;
  if (items.length === 0) return <p className="empty">Vous n’avez publié aucune annonce.</p>;
  return <ul className="room-results">{items.map(({ objet: o, detailCache }) => <ObjetCard key={o.id + ":" + photoVersion}
    o={o} token={token}>
    {detailCache && <p><strong>Détail caché : </strong>{detailCache}</p>}
    {o.type === "TROUVE" && o.statut === "OUVERT" &&
      <p className="room-hours">À déposer au bureau de l’administration avec la référence {o.reference}.</p>}
    {o.statut === "OUVERT" && <div className="action-group">
      {o.categorie !== "PAPIERS" && <label className="secondary">{o.photo ? "Changer la photo" : "Ajouter une photo"}
        <input type="file" hidden accept="image/jpeg,image/png,image/webp" disabled={busy} onChange={e => {
          const file = e.target.files[0];
          e.target.value = "";
          const problem = photoError(file);
          if (problem) { setError(problem); return; }
          if (file) run(() => uploadPhoto(o.id, file, token), "Photo enregistrée.");
        }} />
      </label>}
      {o.photo && <button className="secondary" disabled={busy}
        onClick={() => run(() => api("/objets/" + o.id + "/photo", { method: "DELETE", token }), "Photo retirée.")}>
        Retirer la photo</button>}
      <button className="secondary" disabled={busy}
        onClick={() => run(() => api("/objets/" + o.id + "/retrait", { method: "POST", token }), "Annonce " + o.reference + " retirée.")}>
        {o.type === "PERDU" ? "Je l’ai retrouvé : retirer" : "Retirer l’annonce"}</button>
    </div>}
    {o.type === "PERDU" && o.statut === "OUVERT" && <>
      <button className="link-btn" onClick={() => toggleMatches(o.id)}>
        {matches[o.id] ? "Masquer les correspondances" : "Voir les objets trouvés qui pourraient correspondre"}</button>
      {matches[o.id] && (matches[o.id].length === 0 ? <p>Aucune correspondance pour l’instant.</p>
        : <ul className="incident-history">{matches[o.id].map(m => <li key={m.id}>
          {m.reference} · {m.titre} · {m.lieu} · trouvé le {dayLabel(m.date)}</li>)}</ul>)}
    </>}
  </ObjetCard>)}</ul>;
}

function Claims({ token, fail, revision }) {
  const [items, setItems] = useState(null);
  useEffect(() => {
    const controller = new AbortController();
    api("/objets/mes-demandes", { token, signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setItems(data); })
      .catch(err => { if (!controller.signal.aborted) fail(err); });
    return () => controller.abort();
  }, [token, revision]); // eslint-disable-line react-hooks/exhaustive-deps

  if (items === null) return <p role="status">Chargement…</p>;
  if (items.length === 0) return <p className="empty">Aucune demande de restitution. Repérez votre objet dans
    « Rechercher » puis cliquez sur « C’est à moi ? ».</p>;
  return <ul className="room-results">{items.map(d => <li className="list-panel" key={d.id}>
    <p className="home-space">{d.reference} · {campusDateTime(d.dateDemande)}</p>
    <h2>{d.titre}</h2>
    <p><span className={"status " + (d.statut === "REFUSEE" ? "REFUSEE" : d.statut === "ACCEPTEE" ? "CONFIRMEE" : "EN_ATTENTE")}>
      {d.objetStatut === "RESTITUE" && d.statut === "ACCEPTEE" ? "Objet remis" : demandeStatus[d.statut]}</span></p>
    {d.statut === "ACCEPTEE" && (d.objetStatut === "RESTITUE" ? <p>Objet remis. Bonne journée !</p>
      : <p>Présentez-vous au bureau de l’administration avec votre carte et la référence {d.reference}.</p>)}
    {d.motif && <p><strong>Motif : </strong>{d.motif}</p>}
    <p className="room-hours">Votre description : {d.preuve}</p>
  </li>)}</ul>;
}
