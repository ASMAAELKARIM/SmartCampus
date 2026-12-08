import { createRoot } from "react-dom/client";
import { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import Registration from "./Registration";
import Login from "./SessionPage";
import Dashboard from "./Admin";
import RoomCatalog from "./RoomCatalog";
import MyReservations from "./MyReservations";
import MyIncidents from "./MyIncidents";
import LostFound from "./LostFound";
import TechnicianInterventions from "./TechnicianInterventions";
import Home from "./Home";
import AccountDialog from "./AccountDialog";
import ForgotPassword from "./ForgotPassword";
import "./style.css";

function readConfirmationToken() {
  const token = window.location.hash.slice(1);
  if (token) history.replaceState(null, "", location.pathname + location.search);
  return token;
}

function isAdmin(role) {
  return role === "ADMIN" || role === "SUPERADMIN";
}

// Menu de chaque profil : adresse de la page → libellé (dans l'ordre d'affichage).
const userPages = {
  "/accueil": "Accueil", "/salles": "Salles", "/mes-reservations": "Mes réservations", "/signalements": "Signalements",
  "/objets": "Objets perdus",
};
const adminPages = {
  "/accueil": "Accueil", "/salles": "Salles", "/admin/reservations": "Réservations",
  "/admin/incidents": "Incidents", "/admin/objets": "Objets", "/admin/inscriptions": "Inscriptions", "/admin/comptes": "Comptes",
};
// SC-50 : le technicien voit ses interventions et consulte les salles, sans réserver.
const technicianPages = { "/accueil": "Accueil", "/interventions": "Mes interventions", "/salles": "Salles" };
const adminTabs = {
  "/admin/inscriptions": "review", "/admin/comptes": "users", "/admin/reservations": "reservations",
  "/admin/incidents": "incidents", "/admin/objets": "objets",
};
const adminTabPaths = Object.fromEntries(Object.entries(adminTabs).map(([href, tab]) => [tab, href]));

function pagesFor(role) {
  return isAdmin(role) ? adminPages : role === "TECHNICIAN" ? technicianPages : userPages;
}

function isPrivatePath(path) {
  return path in userPages || path in adminPages || path in technicianPages || path === "/admin";
}

// La session survit à un rafraîchissement mais pas à la fermeture de l'onglet (sessionStorage).
const SESSION_KEY = "smartcampus.session";
function readStoredSession() {
  try {
    const stored = JSON.parse(sessionStorage.getItem(SESSION_KEY));
    return stored?.token && stored?.me ? stored : null;
  } catch {
    return null;
  }
}
function storeSession(value) {
  try {
    if (value) sessionStorage.setItem(SESSION_KEY, JSON.stringify(value));
    else sessionStorage.removeItem(SESSION_KEY);
  } catch {
    // Stockage indisponible (navigation privée…) : la session reste en mémoire.
  }
}

function App() {
  const [path, setPath] = useState(location.pathname);
  const [session, setSession] = useState(readStoredSession);
  const [message, setMessage] = useState("");
  const [accountOpen, setAccountOpen] = useState(false);
  const [emailToken, setEmailToken] = useState(readConfirmationToken);
  const [pending, setPending] = useState({ reservations: 0, inscriptions: 0, incidents: 0, objets: 0 });
  const role = session?.me.role;
  const canManage = isAdmin(role);
  const pages = session ? pagesFor(role) : {};
  const passwordReset = !session && path === "/mot-de-passe";
  const registration = !session && !isPrivatePath(path) && !["/connexion", "/mot-de-passe"].includes(path);

  const go = useCallback((next, replace = false) => {
    if (location.pathname !== next) {
      history[replace ? "replaceState" : "pushState"](null, "", next);
    }
    setAccountOpen(false);
    setPath(next);
    window.scrollTo(0, 0);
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

  useEffect(() => storeSession(session), [session]);

  const endSession = useCallback((reason = "") => {
    setSession(null);
    setMessage(reason);
    go("/connexion", true);
  }, [go]);

  // Une session restaurée est revérifiée auprès du serveur (compte bloqué, jeton expiré…).
  const token = session?.token;
  useEffect(() => {
    if (!token) return undefined;
    const controller = new AbortController();
    api("/me", { token, signal: controller.signal })
      .then(me => setSession(current => current && current.token === token ? { ...current, me } : current))
      .catch(err => {
        if (!controller.signal.aborted && (err.status === 401 || err.status === 403)) {
          endSession("Votre session a expiré. Reconnectez-vous.");
        }
      });
    return () => controller.abort();
  }, [token, endSession]);

  // Chaque profil n'accède qu'à ses pages ; les autres adresses ramènent à l'accueil.
  useEffect(() => {
    if (session) {
      if (!(path in pages)) {
        go(path === "/admin" && canManage ? "/admin/inscriptions" : "/accueil", true);
        return;
      }
      document.title = pages[path] + " · SmartCampus";
    } else {
      document.title = (passwordReset ? "Mot de passe" : registration ? "Inscription" : "Connexion") + " · SmartCampus";
    }
  }, [canManage, go, pages, passwordReset, path, registration, session]);

  // Pastilles du menu administrateur : ce qui attend une décision.
  useEffect(() => {
    if (!canManage || !token) return undefined;
    const controller = new AbortController();
    const load = () => Promise.all([
      api("/admin/reservations?statut=EN_ATTENTE", { token, signal: controller.signal }),
      api("/admin/inscriptions", { token, signal: controller.signal }),
      api("/admin/incidents", { token, signal: controller.signal }),
      api("/admin/objets/demandes?statut=EN_ATTENTE", { token, signal: controller.signal }),
    ]).then(([requests, registrations, incidents, claims]) => {
      // SC-53 : incidents ouverts encore sans technicien.
      if (!controller.signal.aborted) setPending({ reservations: requests.length, inscriptions: registrations.length,
        incidents: incidents.filter(i => !i.technicien).length, objets: claims.length });
    }).catch(() => {});
    load();
    const timer = setInterval(load, 60_000);
    return () => {
      controller.abort();
      clearInterval(timer);
    };
  }, [canManage, token, path]);

  function enter(value) {
    setSession(value);
    setMessage("");
    go(path in pagesFor(value.me.role) ? path : "/accueil", true);
  }

  function logout() {
    const current = session.token;
    endSession();
    api("/logout", { method: "POST", token: current }).catch(() => {});
  }

  function follow(event, href) {
    if (event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    go(href);
  }

  const badges = { "/admin/reservations": pending.reservations, "/admin/inscriptions": pending.inscriptions,
    "/admin/incidents": pending.incidents, "/admin/objets": pending.objets };

  function page() {
    if (!(path in pages)) return null;
    if (path === "/accueil") return <Home session={session} go={go} endSession={endSession} />;
    if (path === "/signalements") return <MyIncidents token={session.token} endSession={endSession} />;
    if (path === "/objets") return <LostFound token={session.token} endSession={endSession} />;
    if (path === "/interventions") return <TechnicianInterventions token={session.token} endSession={endSession} />;
    if (path === "/mes-reservations") {
      return <MyReservations token={session.token} endSession={endSession} close={() => go("/salles")} />;
    }
    if (path in adminTabs) {
      return <Dashboard session={session} endSession={endSession} tab={adminTabs[path]}
        onTab={tab => go(adminTabPaths[tab])} />;
    }
    return <RoomCatalog token={session.token} canManage={canManage} teacher={role === "TEACHER"}
      readOnly={role === "TECHNICIAN"} endSession={endSession} showMine={() => go("/mes-reservations")} />;
  }

  return (
    <>
      <header className="top">
        <div className="top-inner">
          <a className="brand" href={session ? "/accueil" : "/"}
            onClick={session ? event => follow(event, "/accueil") : undefined}>
            <span className="mark" aria-hidden="true">S</span>SmartCampus
          </a>
          <nav aria-label="Navigation principale">
            {session ? <>
              <div className="main-links">
                {Object.entries(pages).map(([href, label]) => <a key={href} href={href}
                  onClick={event => follow(event, href)} aria-current={path === href ? "page" : undefined}>
                  {label}
                  {badges[href] > 0 && <span className="nav-badge" aria-label={badges[href] + " en attente"}>
                    {badges[href]}</span>}
                </a>)}
              </div>
              <div className="session-tools">
                <button className="account-icon labelled" title="Mon compte" aria-label="Mon compte" aria-haspopup="dialog"
                  onClick={() => setAccountOpen(true)}>
                  <svg aria-hidden="true" viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.3"/><path d="M5 20v-1a7 7 0 0 1 14 0v1"/></svg>
                  <span>Mon compte</span>
                </button>
                <button className="account-icon labelled" title="Se déconnecter" aria-label="Se déconnecter" onClick={logout}>
                  <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M10 4H5v16h5m-1-8h12m-5-5 5 5-5 5"/></svg>
                  <span>Déconnexion</span>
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
        {session ? page()
          : passwordReset ? <ForgotPassword key={emailToken} token={emailToken}
              back={() => { setEmailToken(""); go("/connexion"); }}
              done={(reason) => { setEmailToken(""); setMessage(reason); go("/connexion", true); }} />
          : registration ? <Registration key={emailToken} initialToken={emailToken} /> : <>
            {message && <p className="session-msg" role="status">{message}</p>}
            <Login onLogin={enter} onForgot={() => { setMessage(""); go("/mot-de-passe"); }} />
          </>}
      </main>
      {session && accountOpen && <AccountDialog me={session.me} close={() => setAccountOpen(false)}
        openAdmin={canManage ? () => go("/admin/comptes") : undefined} />}
    </>
  );
}

createRoot(document.getElementById("root")).render(<App />);
