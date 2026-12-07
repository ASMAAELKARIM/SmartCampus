import { useState } from "react";
import { api } from "./api";

/**
 * Mot de passe oublié : sans jeton, on demande le lien par courriel ;
 * avec le jeton du lien (après #), on choisit le nouveau mot de passe.
 */
export default function ForgotPassword({ token, done, back }) {
  const [sent, setSent] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    if (token && values.password !== values.confirmation) {
      setError("Les deux mots de passe ne sont pas identiques.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      if (token) {
        const reply = await api("/mot-de-passe/reinitialiser", {
          method: "POST", body: { token, password: values.password },
        });
        done(reply.message);
      } else {
        const reply = await api("/mot-de-passe/oubli", { method: "POST", body: { email: values.email } });
        setSent(reply.message);
      }
    } catch (err) {
      setError(err instanceof TypeError ? "Connexion indisponible. Réessayez." : err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="card login">
      <h1>{token ? "Nouveau mot de passe" : "Mot de passe oublié"}</h1>
      {sent ? <>
        <p role="status">{sent}</p>
        <p className="room-hours">Le lien est valable 30 minutes et ne sert qu’une fois. Pensez à vérifier vos courriers indésirables.</p>
        <button className="secondary" onClick={back}>Retour à la connexion</button>
      </> : <form onSubmit={submit} onChange={() => setError("")}>
        {token ? <>
          <label>Nouveau mot de passe
            <input name="password" type="password" autoComplete="new-password" required minLength={8} maxLength={72} autoFocus />
          </label>
          <label>Confirmer le mot de passe
            <input name="confirmation" type="password" autoComplete="new-password" required minLength={8} maxLength={72} />
          </label>
        </> : <>
          <p>Indiquez votre adresse institutionnelle : nous vous enverrons un lien pour choisir un nouveau mot de passe.</p>
          <label>Adresse institutionnelle
            <input name="email" type="email" autoComplete="username" required maxLength={255} autoFocus />
          </label>
        </>}
        {error && <p className="notice error" role="alert">{error}</p>}
        <div className="action-group">
          <button className="primary" disabled={busy}>
            {busy ? "En cours…" : token ? "Enregistrer le mot de passe" : "Recevoir le lien"}
          </button>
          <button type="button" className="secondary" disabled={busy} onClick={back}>Retour à la connexion</button>
        </div>
      </form>}
    </section>
  );
}
