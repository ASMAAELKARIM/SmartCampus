import { useState } from "react";
import { api } from "./api";

// Sert aussi à créer un technicien (SC-50) : même formulaire, autre adresse d'API et autre titre.
export default function CreateAdministrator({ token, endSession, onCreated,
  path = "/superadmin/administrateurs", title = "Créer un administrateur" }) {
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const account = await api(path, {
        method: "POST", token, body: Object.fromEntries(new FormData(form)),
      });
      form.reset();
      setNotice("Compte créé pour " + account.email + ". Après vérification de son adresse et activation du second facteur, approuvez son dossier dans les inscriptions à traiter.");
      onCreated();
    } catch (err) {
      if (err.status === 401) endSession("Votre session a expiré. Reconnectez-vous.");
      else setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <details className="list-panel admin-create">
      <summary>{title}</summary>
      <form onSubmit={submit}>
        <div className="pair">
          <label>Prénom<input name="firstName" required maxLength={255} /></label>
          <label>Nom<input name="lastName" required maxLength={255} /></label>
        </div>
        <label>Adresse institutionnelle<input name="email" required type="email" maxLength={255} /></label>
        <label>Mot de passe du compte<input name="password" required type="password"
          autoComplete="new-password" minLength={8} maxLength={72} /></label>
        <button className="primary" disabled={busy}>{busy ? "Création…" : "Créer le compte"}</button>
        {error && <p className="notice error" role="alert">{error}</p>}
        {notice && <p className="notice" role="status">{notice}</p>}
      </form>
    </details>
  );
}
