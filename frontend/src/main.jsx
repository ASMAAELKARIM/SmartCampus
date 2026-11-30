import { createRoot } from "react-dom/client";
import { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import Registration from "./Registration";
import Login from "./SessionPage";
import Dashboard from "./Admin";
import RoomCatalog from "./RoomCatalog";
import AccountDialog from "./AccountDialog";
import "./style.css";

function readConfirmationToken() {
  const token = window.location.hash.slice(1);
  if (token) history.replaceState(null, "", location.pathname + location.search);
  return token;
}

function isAdmin(role) {
  return role === "ADMIN" || role === "SUPERADMIN";
}

function App() {
  const [path, setPath] = useState(location.pathname);
  const [session, setSession] = useState(null);
  const [message, setMessage] = useState("");
  const [accountOpen, setAccountOpen] = useState(false);
  const [emailToken, setEmailToken] = useState(readConfirmationToken);
  const canManage = isAdmin(session?.me.role);
  const admin = canManage && path === "/admin";
  const registration = !session && !["/admin", "/connexion", "/salles"].includes(path);

  const go = useCallback((next, replace = false) => {
    if (location.pathname !== next) {
      history[replace ? "replaceState" : "pushState"](null, "", next);
    }
    setAccountOpen(false);
    setPath(next);
  }, []);

  useEffect(() => {
    const onBack = () => {
      setAccountOpen(false);
      setPath(location.pathname);
    };
    const onLink = () => setEmailToken(readConfirmationToken());
    window.addEventListener("popstate", onBack);
    window.addEventListener("hashchange", onLink);
    return () => {
      window.removeEventListener("popstate", onBack);
      window.removeEventListener("hashchange", onLink);
    };
  }, []);

  useEffect(() => {
    if (session && path !== "/salles" && !admin) go("/salles", true);
    document.title = (session ? (admin ? "Administration" : "Salles") : registration ? "Inscription" : "Connexion") + " · SmartCampus";
  }, [admin, go, path, registration, session]);

  function enter(value) {
    setSession(value);
    setMessage("");
    go(isAdmin(value.me.role) && path !== "/salles" ? "/admin" : "/salles", true);
  }
  const endSession = useCallback((reason = "") => {
    setSession(null);
    setMessage(reason);
    go("/connexion", true);
  }, [go]);

  function logout() {
    const token = session.token;
    endSession();
    api("/logout", { method: "POST", token }).catch(() => {});
  }

  function openRooms(event) {
    if (event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    go("/salles");
  }

  return (
    <>
      <header className="top">
        <div className="top-inner">
          <a className="brand" href={session ? "/salles" : "/"} onClick={session ? openRooms : undefined}>
            <span className="mark" aria-hidden="true">S</span>SmartCampus
          </a>
          <nav aria-label="Navigation principale">
            {session ? <>
              <a href="/salles" onClick={openRooms} aria-current={!admin ? "page" : undefined}>Salles</a>
              <div className="session-tools">
                <button className="account-icon" aria-label="Mon compte" title="Mon compte" aria-haspopup="dialog"
                  onClick={() => setAccountOpen(true)}>
                  <svg aria-hidden="true" viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.3"/><path d="M5 20v-1a7 7 0 0 1 14 0v1"/></svg>
                </button>
                <button className="account-icon" aria-label="Se déconnecter" title="Se déconnecter" onClick={logout}>
                  <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M10 4H5v16h5m-1-8h12m-5-5 5 5-5 5"/></svg>
                </button>
              </div>
            </> : <>
              <a href="/inscription" aria-current={registration ? "page" : undefined}>Inscription</a>
              <a href="/connexion" aria-current={!registration ? "page" : undefined}>Connexion</a>
            </>}
          </nav>
        </div>
      </header>
      <main>
        {session ? (admin
          ? <Dashboard session={session} endSession={endSession} />
          : <RoomCatalog token={session.token} canManage={canManage} endSession={endSession} />)
          : registration ? <Registration key={emailToken} initialToken={emailToken} /> : <>
            {message && <p className="session-msg" role="status">{message}</p>}
            <Login onLogin={enter} />
          </>}
      </main>
      {session && accountOpen && <AccountDialog me={session.me} close={() => setAccountOpen(false)}
        openAdmin={canManage ? () => go("/admin") : undefined} />}
    </>
  );
}

createRoot(document.getElementById("root")).render(<App />);
