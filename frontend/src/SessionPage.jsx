import { useState } from "react";
import { api } from "./api";

export default function Login({ onLogin, onForgot }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  async function login(event) {
    event.preventDefault();
    const body = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError("");
    try {
      const session = await api("/login", { method: "POST", body });
      const me = await api("/me", { token: session.token });
      onLogin({ token: session.token, me });
    } catch (err) {
      setError(
        err.status === 401
          ? "Connexion refusée. Vérifiez vos identifiants et l’activation du compte."
          : err.message,
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="card login">
      <h1>Connexion</h1>
      <form onSubmit={login}>
        <label>
          Adresse institutionnelle
          <input name="email" type="email" autoComplete="username" required autoFocus />
        </label>
        <label>
          Mot de passe
          <input name="password" type="password" autoComplete="current-password" required />
        </label>
        {error && (
          <p className="notice error" role="alert">
            {error}
          </p>
        )}
        <button className="primary" disabled={busy}>
          {busy ? "Connexion…" : "Se connecter"}
        </button>
      </form>
      <a href="/mot-de-passe" className="link-btn" onClick={(event) => {
        event.preventDefault();
        onForgot();
      }}>Mot de passe oublié ?</a>
    </section>
  );
}
