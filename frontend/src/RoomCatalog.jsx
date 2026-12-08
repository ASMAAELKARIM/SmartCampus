import { useEffect, useState } from "react";
import { api } from "./api";

import { equipment } from "./roomEquipment";
import { incidentWarning } from "./incidentLabels";
import RoomEditor from "./RoomEditor";
import RoomPeriod from "./RoomPeriod";
import RoomBlocks from "./RoomBlocks";
import RoomBooking from "./RoomBooking";
import RoomTimetable, { campusToday, periodLabel } from "./RoomTimetable";

function equipmentList(room) {
  return room.equipements.map((item) => equipment[item] || item).join(", ") || "Aucun équipement renseigné";
}

// « Mes réservations » est désormais une page du menu : showMine y conduit.
export default function RoomCatalog({ token, endSession, canManage, teacher, showMine, readOnly = false }) {
  // Les techniciens consultent les salles sans réserver (SC-50).
  const canBook = !canManage && !readOnly;
  const [filters, setFilters] = useState({ capaciteMin: "", equipement: "", batiment: "", accessiblePmr: "", debut: "", fin: "" });
  const [search, setSearch] = useState("");
  const [id, setId] = useState(null);
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState(null);
  const [mode, setMode] = useState(null);
  const [notice, setNotice] = useState("");
  const [bookingRoom, setBookingRoom] = useState(null);
  const [scheduleDate, setScheduleDate] = useState(campusToday);
  const [scheduleRevision, setScheduleRevision] = useState(0);
  const path = id === null ? "/salles" + search : "/salles/" + id;
  const current = result?.path === path && result.revision === revision ? result : null;

  useEffect(() => {
    const controller = new AbortController();
    api(path, { token, signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setResult({ path, revision, data });
      })
      .catch((error) => {
        if (controller.signal.aborted) return;
        if (error.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
        else setResult({ path, revision, error: error.message });
      });
    return () => controller.abort();
  }, [path, revision, token, endSession]);

  function searchRooms(event) {
    event.preventDefault();
    const query = new URLSearchParams(Object.entries(filters).filter(([, value]) => value));
    setSearch(query.size ? "?" + query : "");
    setRevision((value) => value + 1);
  }

  function openRoom(room) {
    setNotice("");
    setScheduleDate(new URLSearchParams(search).get("debut")?.slice(0, 10) || campusToday());
    setId(room.id);
  }

  if (bookingRoom) {
    const applied = new URLSearchParams(search);
    return <RoomBooking room={bookingRoom} token={token} endSession={endSession} teacher={teacher}
      period={{ debut: applied.get("debut") || "", fin: applied.get("fin") || "" }}
      cancel={() => setBookingRoom(null)} done={(booking, series) => {
        const when = booking.salle + " le " + periodLabel(booking.debut, booking.fin);
        setNotice(series
          ? "Série enregistrée pour " + booking.salle + " : " + series.reservees.length + " date(s) réservée(s)"
            + (series.ignorees.length ? ", " + series.ignorees.length + " ignorée(s)" : "")
            + ". Le récapitulatif vous a été envoyé par e-mail."
          : booking.statut === "EN_ATTENTE"
          ? "Demande enregistrée pour " + when + ". Elle attend la validation d’un administrateur : " + booking.motif
          : "Réservation confirmée pour " + when + ".");
        setScheduleDate(booking.debut.slice(0, 10));
        setId(booking.salleId);
        setBookingRoom(null);
        setRevision(value => value + 1);
      }} />;
  }

  if (mode && canManage) {
    return <RoomEditor mode={mode} room={mode === "create" ? null : current?.data} token={token} endSession={endSession}
      cancel={() => setMode(null)} done={(room) => {
        setNotice(mode === "delete" ? "Salle supprimée." : "Salle enregistrée.");
        setId(room?.id ?? null);
        setMode(null);
        setRevision((value) => value + 1);
      }} />;
  }

  const hasRooms = id === null && current?.data?.length > 0;

  return (
    <section className="dashboard catalog">
      <div className="dash-head">
        <h1>{id === null ? "Catalogue des salles" : "Fiche de salle"}</h1>
        {canBook && <button className="secondary" onClick={showMine}>Mes réservations</button>}
        {canManage && id === null && <button className="primary" onClick={() => setMode("create")}>Ajouter une salle</button>}
      </div>
      {id === null && <p className="room-hours">{canManage
        ? "Ouvrez une salle pour la modifier, consulter son planning ou la bloquer pour maintenance."
        : readOnly ? "Consultez les salles, leurs équipements et leur planning."
        : "Indiquez d’abord votre créneau : seules les salles libres s’affichent. Ouvrez ensuite une salle pour voir son planning, ou réservez-la directement."}</p>}
      {notice && <p role="status">{notice}</p>}
      {id === null ? (
        <form className="filters" onSubmit={searchRooms}>
          {/* « Quand ? » d'abord : c'est la première question de qui cherche une salle. */}
          <RoomPeriod bookable value={filters} onChange={setFilters} />
          <label>Bâtiment
            <input maxLength={100} value={filters.batiment} onChange={(e) => setFilters({ ...filters, batiment: e.target.value })} />
          </label>
          <label>Accessibilité PMR
            <select value={filters.accessiblePmr} onChange={(e) => setFilters({ ...filters, accessiblePmr: e.target.value })}>
              <option value="">Toutes les salles</option><option value="true">Accessible</option><option value="false">Non accessible</option>
            </select>
          </label>
          <label>Capacité minimale
            <input type="number" min="1" max="2147483647" step="1" placeholder="Nombre de places"
              value={filters.capaciteMin} onChange={(e) => setFilters({ ...filters, capaciteMin: e.target.value })} />
          </label>
          <label>Équipement
            <select value={filters.equipement} onChange={(e) => setFilters({ ...filters, equipement: e.target.value })}>
              <option value="">Tous les équipements</option>
              {Object.entries(equipment).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
            </select>
          </label>
          <button className="primary">Rechercher</button>
        </form>
      ) : <button className="link-btn" onClick={() => setId(null)}>Retour aux résultats</button>}
      <div className={hasRooms ? "catalog-results" : "list-panel"} aria-live="polite">
        {!current ? <p>Chargement…</p> : current.error ? (
          <>
            <p className="notice error" role="alert">{current.error}</p>
            <button className="secondary" onClick={() => setRevision((value) => value + 1)}>Réessayer</button>
          </>
        ) : id !== null ? (
          <>
            <h2>{current.data.nom}</h2>
            <dl>
              <dt>Bâtiment</dt><dd>{current.data.batiment || "À renseigner"}</dd>
              <dt>Accessibilité PMR</dt><dd>{current.data.accessiblePmr == null ? "À renseigner" : current.data.accessiblePmr ? "Accessible" : "Non accessible"}</dd>
              <dt>Capacité</dt><dd>{current.data.capacite} places</dd>
              <dt>Équipements</dt><dd>{equipmentList(current.data)}</dd>
              <dt>Réservation</dt><dd>{current.data.validationRequise ? "Soumise à validation administrative" : "Confirmation immédiate"}</dd>
            </dl>
            {/* SC-52 : incidents ouverts sur la salle, visibles avant de réserver. */}
            {!!current.data.incidents?.length && <div className="notice error" role="status">
              <strong>Incident{current.data.incidents.length > 1 ? "s" : ""} en cours sur cette salle</strong>
              <ul className="incident-history">{current.data.incidents.map(a => <li key={a.reference}>
                {incidentWarning(a)} ({a.reference})</li>)}</ul>
            </div>}
            {canManage ? <div className="action-group">
              <button className="secondary" onClick={() => setMode("edit")}>Modifier</button>
              <button className="secondary" onClick={() => setMode("delete")}>Supprimer</button>
            </div> : canBook && <div className="action-group">
              <button className="primary" onClick={() => setBookingRoom(current.data)}>Réserver cette salle</button>
            </div>}
            <RoomTimetable roomId={id} date={scheduleDate} setDate={setScheduleDate} token={token}
              revision={scheduleRevision} endSession={endSession} />
            {canManage && <RoomBlocks key={id} roomId={id} token={token} endSession={endSession}
              onChange={() => setScheduleRevision(n => n + 1)} />}
          </>
        ) : current.data.length === 0 ? (
          <p>{search ? "Aucune salle ne correspond à ces critères." : "Aucune salle dans le catalogue."}</p>
        ) : (
          <ul className="room-results" aria-label="Salles correspondant à la recherche">
            {current.data.map((room) => (
              <li key={room.id}>
                <button type="button" className="room-card" aria-label={room.nom}
                  aria-describedby={"room-info-" + room.id}
                  onClick={() => openRoom(room)}>
                  <span className="room-card-building">
                    <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M4 21h16M6 21V4h10v17m0-12h3v12M9 8h1m2 0h1m-4 4h1m2 0h1m-4 9v-5h4v5"/></svg>
                    {room.batiment ? "Bâtiment · " + room.batiment : "Bâtiment à renseigner"}
                  </span>
                  <span className="room-card-title">{room.nom}</span>
                  <span className="room-card-arrow" aria-hidden="true">↗</span>
                  <span className="room-card-info" id={"room-info-" + room.id}>
                    <span className="room-card-capacity">
                      <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M5 13V5a1 1 0 0 1 1-1h9a1 1 0 0 1 1 1v8M4 13h14v4H4zm2 4v4m10-4v4"/></svg>
                      {room.capacite} {room.capacite === 1 ? "place" : "places"}
                    </span>
                    <span className="room-card-equipment">
                      {room.equipements.length ? room.equipements.map((item) => (
                        <span className="equipment-tag" key={item}>{equipment[item] || item}</span>
                      )) : <span>Aucun équipement renseigné</span>}
                    </span>
                    {room.validationRequise && <span className="equipment-tag">Sur validation</span>}
                    {room.incidents?.map(a => <span className="status REFUSEE" key={a.reference}>⚠ {incidentWarning(a)}</span>)}
                  </span>
                </button>
                {/* Les actions sont posées dans le bas de la carte (voir .room-actions). */}
                {canBook && <div className="room-actions">
                  <button className="primary book-room" aria-label={"Réserver " + room.nom} onClick={() => setBookingRoom(room)}>
                    {room.prioriteEnseignantRequise ? "Réserver en priorité" : "Réserver"}
                  </button>
                  <button className="secondary" aria-label={"Planning de " + room.nom} onClick={() => openRoom(room)}>Planning</button>
                </div>}
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
