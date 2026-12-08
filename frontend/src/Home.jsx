import { useEffect, useState } from "react";
import { api } from "./api";
import { campusToday, periodLabel } from "./RoomTimetable";
import { isActive, reservationStatus } from "./reservationStatus";

const spaces = { STUDENT: "Espace étudiant", TEACHER: "Espace enseignant", ADMIN: "Espace administrateur",
  SUPERADMIN: "Espace super administrateur", TECHNICIAN: "Espace technicien" };

function hours(minutes) {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m ? h + " h " + String(m).padStart(2, "0") : h + " h";
}

/** Jauge d'utilisation d'un quota, dans les couleurs de l'application. */
function Meter({ label, value, max, text }) {
  const percent = Math.min(100, Math.round((value / max) * 100));
  return <div className="meter-row">
    <div className="meter-label"><span>{label}</span><strong>{text}</strong></div>
    <div className="meter" role="progressbar" aria-label={label} aria-valuemin={0} aria-valuemax={max} aria-valuenow={value}>
      <span className={percent >= 100 ? "full" : ""} style={{ width: percent + "%" }} />
    </div>
  </div>;
}

function Shortcut({ title, text, onClick, primary }) {
  return <button className={"home-shortcut" + (primary ? " primary" : "")} onClick={onClick}>
    <strong>{title}</strong><span>{text}</span>
  </button>;
}

/** Accueil étudiant / enseignant : aujourd'hui, à venir, ma semaine et raccourcis. */
function MemberHome({ session, go, endSession }) {
  const token = session.token;
  const teacher = session.me.role === "TEACHER";
  const [items, setItems] = useState(null);
  const [quota, setQuota] = useState(null);
  const [revision, setRevision] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    const options = { token, signal: controller.signal };
    api("/reservations", options).then(data => { if (!controller.signal.aborted) setItems(data); })
      .catch(err => {
        if (controller.signal.aborted) return;
        if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    // La jauge est un complément : si elle est indisponible, le reste de l'accueil s'affiche.
    api("/reservations/quota", options).then(data => { if (!controller.signal.aborted) setQuota(data); })
      .catch(() => {});
    return () => controller.abort();
  }, [token, revision, endSession]);

  async function checkIn(id) {
    setBusy(true);
    setError("");
    try {
      await api("/reservations/" + id + "/presence", { method: "POST", token });
      setNotice("Présence confirmée. Bonne séance !");
      setRevision(n => n + 1);
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally { setBusy(false); }
  }

  const today = campusToday();
  const active = items?.filter(r => isActive(r.statut)) ?? [];
  const todays = active.filter(r => r.debut.slice(0, 10) === today);
  const upcoming = active.filter(r => r.debut.slice(0, 10) > today).slice(0, 3);
  const attention = items?.filter(r => ["REMPLACEE", "REFUSEE", "LIBEREE"].includes(r.statut)) ?? [];
  const waiting = active.filter(r => r.statut === "EN_ATTENTE").length;

  return <>
    {notice && <p className="notice" role="status">{notice}</p>}
    {error && <p className="notice error" role="alert">{error}</p>}
    {attention.length > 0 && <p className="notice error" role="status">
      {attention.length === 1 ? "Une réservation a été remplacée, refusée ou libérée." : attention.length + " réservations ont été remplacées, refusées ou libérées."}
      {" "}<button className="link-btn" onClick={() => go("/mes-reservations")}>Voir le détail</button></p>}
    <div className="home-grid">
      <section className="list-panel home-today">
        <h2>Aujourd’hui</h2>
        {items === null ? !error && <p>Chargement…</p> : todays.length === 0 ? <p>Aucune réservation aujourd’hui.</p> : <>
          <p className="room-hours">Confirmez votre présence entre 15 min avant et 15 min après le début, sinon la salle est libérée.</p>
          <ul className="home-list">{todays.map(r => <li key={r.id}>
            <div><strong>{r.salle}</strong>{r.batiment && " · " + r.batiment}<br />{periodLabel(r.debut, r.fin)}</div>
            {r.statut === "CONFIRMEE" && !r.presenceConfirmee
              ? <button className="primary" disabled={busy} onClick={() => checkIn(r.id)}>Je suis présent(e)</button>
              : <span className={"status " + (r.presenceConfirmee ? "CONFIRMEE" : r.statut)}>
                {r.presenceConfirmee ? "Présence confirmée" : reservationStatus[r.statut]}</span>}
          </li>)}</ul>
        </>}
      </section>

      <section className="list-panel">
        <h2>Prochaines réservations</h2>
        {items === null ? !error && <p>Chargement…</p> : upcoming.length === 0 ? <p>Rien de prévu pour l’instant.</p> :
          <ul className="home-list">{upcoming.map(r => <li key={r.id}>
            <div><strong>{r.salle}</strong>{r.batiment && " · " + r.batiment}<br />{periodLabel(r.debut, r.fin)}</div>
            <span className={"status " + r.statut}>{reservationStatus[r.statut]}</span>
          </li>)}</ul>}
        <button className="link-btn" onClick={() => go("/mes-reservations")}>Toutes mes réservations</button>
      </section>

      <section className="list-panel">
        <h2>{teacher ? "Mes règles de réservation" : "Ma semaine"}</h2>
        {quota && (teacher ? <ul className="home-rules">
          <li>Pas de quota hebdomadaire pour les enseignants.</li>
          <li>Réservation jusqu’à {quota.horizonJours} jours à l’avance.</li>
          <li>Priorité sur les réservations étudiantes, plus de 24 h avant le début.</li>
          <li>Séances régulières : cochez « Répéter ce créneau chaque semaine » en réservant.</li>
        </ul> : <>
          <Meter label="Heures réservées cette semaine" value={quota.minutesCetteSemaine}
            max={quota.heuresMaxParSemaine * 60} text={hours(quota.minutesCetteSemaine) + " / " + quota.heuresMaxParSemaine + " h"} />
          <Meter label="Réservations à venir" value={quota.reservationsAVenir} max={quota.reservationsAVenirMax}
            text={quota.reservationsAVenir + " / " + quota.reservationsAVenirMax} />
          <p className="room-hours">Au-delà, votre demande attend la validation d’un administrateur.
            Réservation jusqu’à {quota.horizonJours} jours à l’avance.</p>
        </>)}
        {waiting > 0 && <p className="room-hours">{waiting === 1 ? "1 demande attend" : waiting + " demandes attendent"} la validation d’un administrateur.</p>}
      </section>

      <section className="list-panel">
        <h2>Raccourcis</h2>
        <div className="home-shortcuts">
          <Shortcut primary title="Réserver une salle" text="Choisissez un créneau, la liste ne montre que les salles libres."
            onClick={() => go("/salles")} />
          {teacher && <Shortcut title="Réserver chaque semaine" text="Ouvrez une salle, puis cochez « Répéter ce créneau »."
            onClick={() => go("/salles")} />}
          <Shortcut title="Mes réservations" text="Modifier, annuler, suivre vos demandes." onClick={() => go("/mes-reservations")} />
          {/* SC-53 : signaler une panne et suivre ses signalements. */}
          <Shortcut title="Signaler un incident" text="Équipement en panne, fuite, dégradation : suivez ensuite vos signalements."
            onClick={() => go("/signalements")} />
          {/* LOST : chercher ou déclarer un objet perdu ou trouvé. */}
          <Shortcut title="Objets perdus et trouvés" text="Cherchez un objet perdu ou déclarez un objet trouvé."
            onClick={() => go("/objets")} />
        </div>
      </section>
    </div>
  </>;
}

/** Accueil administrateur : ce qui attend une décision, puis les accès aux outils. */
function AdminHome({ session, go, endSession }) {
  const token = session.token;
  const [data, setData] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    const options = { token, signal: controller.signal };
    Promise.all([api("/admin/reservations?statut=EN_ATTENTE", options), api("/admin/inscriptions", options),
      api("/admin/reservations", options), api("/admin/incidents", options),
      api("/admin/objets/demandes?statut=EN_ATTENTE", options)])
      .then(([requests, registrations, bookings, incidents, claims]) => {
        if (controller.signal.aborted) return;
        const today = campusToday();
        setData({
          requests: requests.length,
          registrations: registrations.length,
          today: bookings.filter(r => isActive(r.statut) && r.debut.slice(0, 10) === today).length,
          // SC-53 : incidents ouverts sans technicien ; la liste arrive déjà triée, les critiques d'abord.
          incidents: incidents.filter(i => !i.technicien).length,
          critical: incidents.filter(i => i.priorite === "CRITIQUE"),
          claims: claims.length,
        });
      })
      .catch(err => {
        if (controller.signal.aborted) return;
        if (err.status === 401 || err.status === 403) endSession("Votre accès a expiré. Reconnectez-vous.");
        else setError(err.message);
      });
    return () => controller.abort();
  }, [token, endSession]);

  // [libellé, valeur, action, page, demande-t-elle une décision ?]
  const stats = [
    ["Demandes de réservation à traiter", data?.requests, "Traiter les demandes", "/admin/reservations", true],
    ["Inscriptions à valider", data?.registrations, "Examiner les dossiers", "/admin/inscriptions", true],
    ["Incidents à traiter", data?.incidents, "Voir les incidents", "/admin/incidents", true],
    ["Demandes de restitution", data?.claims, "Vérifier les demandes", "/admin/objets", true],
    ["Réservations aujourd’hui", data?.today, "Voir les réservations", "/admin/reservations", false],
  ];

  return <>
    {error && <p className="notice error" role="alert">{error}</p>}
    {!!data?.critical.length && <p className="notice error" role="status">
      {data.critical.length === 1 ? "1 incident critique est ouvert" : data.critical.length + " incidents critiques sont ouverts"}
      {" : "}{data.critical.slice(0, 3).map(i => i.reference + " (" + i.salle + ")").join(", ")}.{" "}
      <button className="link-btn" onClick={() => go("/admin/incidents")}>Traiter maintenant</button></p>}
    <div className="home-stats">
      {stats.map(([label, value, action, href, decision]) => <section className="list-panel home-stat" key={label}>
        <span className="home-stat-value">{value ?? "…"}</span>
        <h2>{label}</h2>
        <button className={decision && value > 0 ? "primary" : "secondary"} onClick={() => go(href)}>{action}</button>
      </section>)}
    </div>
    <section className="list-panel">
      <h2>Raccourcis</h2>
      <div className="home-shortcuts">
        <Shortcut primary title="Gérer les salles" text="Ajouter, modifier, bloquer une salle pour maintenance." onClick={() => go("/salles")} />
        <Shortcut title="Réservations" text="Approuver, refuser ou annuler avec un motif." onClick={() => go("/admin/reservations")} />
        <Shortcut title="Comptes utilisateurs" text="Rechercher, bloquer ou débloquer un compte." onClick={() => go("/admin/comptes")} />
        <Shortcut title="Incidents" text="Assigner un technicien, rejeter, bloquer une salle." onClick={() => go("/admin/incidents")} />
      </div>
    </section>
  </>;
}

/** Accueil technicien (SC-50) : ce qui l'attend, les plus urgentes d'abord. */
function TechnicianHome({ session, go, endSession }) {
  const token = session.token;
  const [items, setItems] = useState(null);
  const [error, setError] = useState("");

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
  }, [token, endSession]);

  const open = items?.filter(i => i.statut === "SIGNALE" || i.statut === "EN_COURS") ?? [];
  const stats = [
    ["À commencer", items && open.filter(i => i.statut === "SIGNALE").length],
    ["En cours", items && open.filter(i => i.statut === "EN_COURS").length],
    ["Critiques ouvertes", items && open.filter(i => i.priorite === "CRITIQUE").length],
  ];

  return <>
    {error && <p className="notice error" role="alert">{error}</p>}
    <div className="home-stats">
      {stats.map(([label, value]) => <section className="list-panel home-stat" key={label}>
        <span className="home-stat-value">{value ?? "…"}</span>
        <h2>{label}</h2>
      </section>)}
    </div>
    <div className="home-grid">
      <section className="list-panel home-today">
        <h2>Prochaines interventions</h2>
        {items === null ? !error && <p>Chargement…</p> : open.length === 0 ? <p>Aucune intervention en attente.</p> :
          <ul className="home-list">{open.slice(0, 4).map(i => <li key={i.id}>
            <div><strong>{i.salle}</strong>{i.batiment && " · " + i.batiment}<br />{i.reference} · {i.description}</div>
            <span className={"status incident-" + i.statut}>{i.statut === "SIGNALE" ? "À commencer" : "En cours"}</span>
          </li>)}</ul>}
        <button className="link-btn" onClick={() => go("/interventions")}>Toutes mes interventions</button>
      </section>
      <section className="list-panel">
        <h2>Raccourcis</h2>
        <div className="home-shortcuts">
          <Shortcut primary title="Mes interventions" text="Commencer une intervention ou la déclarer résolue."
            onClick={() => go("/interventions")} />
          <Shortcut title="Salles" text="Consulter les salles, leurs équipements et leur planning." onClick={() => go("/salles")} />
        </div>
      </section>
    </div>
  </>;
}

export default function Home({ session, go, endSession }) {
  const { me } = session;
  const admin = me.role === "ADMIN" || me.role === "SUPERADMIN";
  return <section className="dashboard home">
    <div className="dash-head">
      <div>
        <p className="home-space">{spaces[me.role]}</p>
        <h1>Bonjour{me.firstName ? " " + me.firstName : ""}</h1>
      </div>
    </div>
    {admin ? <AdminHome session={session} go={go} endSession={endSession} />
      : me.role === "TECHNICIAN" ? <TechnicianHome session={session} go={go} endSession={endSession} />
      : <MemberHome session={session} go={go} endSession={endSession} />}
  </section>;
}
