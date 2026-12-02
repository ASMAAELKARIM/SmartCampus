const bookingHint = "Choisissez un créneau le même jour, entre 8 h et 12 h ou entre 14 h et 18 h.";

export function periodError({ debut, fin }, bookable) {
  if (!debut || !fin) return "";
  if (fin <= debut) return "La fin doit être postérieure au début.";
  if (bookable) {
    const [day, start] = debut.split("T");
    const [lastDay, end] = fin.split("T");
    const morning = start >= "08:00" && end <= "12:00";
    const afternoon = start >= "14:00" && end <= "18:00";
    if (day !== lastDay || !(morning || afternoon)) return bookingHint;
  }
  return "";
}

export default function RoomPeriod({ value, onChange, required = false, bookable = false }) {
  return (
    <fieldset className="room-period">
      <legend>Créneau · heure du campus</legend>
      {bookable && <p className="room-hours">Salles réservables de 8 h à 12 h et de 14 h à 18 h.</p>}
      <div className="pair">
        <label>Début<input type="datetime-local" name="debut" value={value.debut}
          required={required || Boolean(value.fin)} onChange={(e) => onChange({ ...value, debut: e.target.value })} /></label>
        <label>Fin<input type="datetime-local" name="fin" value={value.fin} min={value.debut || undefined}
          required={required || Boolean(value.debut)} onChange={(e) => onChange({ ...value, fin: e.target.value })}
          ref={(input) => input?.setCustomValidity(periodError(value, bookable))} /></label>
      </div>
    </fieldset>
  );
}
