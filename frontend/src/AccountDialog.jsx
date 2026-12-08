import { useEffect, useRef } from "react";

const roles = { STUDENT: "Étudiant", TEACHER: "Enseignant", ADMIN: "Administrateur", SUPERADMIN: "Super administrateur",
  TECHNICIAN: "Technicien" };

export default function AccountDialog({ me, close, openAdmin }) {
  const dialog = useRef(null);
  const academic = me.studentProfile || me.teacherProfile;
  useEffect(() => {
    const element = dialog.current;
    element.showModal();
    return () => element.close();
  }, []);
  return (
    <dialog ref={dialog} className="account-dialog" aria-labelledby="account-title" onCancel={close}>
      <h2 id="account-title">Mon compte</h2>
      <p>{[me.firstName, me.lastName].filter(Boolean).join(" ")}</p>
      <dl>
        <dt>Adresse institutionnelle</dt>
        <dd>{me.email}</dd>
        <dt>Profil</dt>
        <dd>{roles[me.role]}</dd>
        {academic && (
          <>
            <dt>{me.studentProfile ? "Filière" : "Département"}</dt>
            <dd>{academic.filiere || academic.departement}</dd>
            <dt>{me.studentProfile ? "CNE" : "Matricule"}</dt>
            <dd>{academic.cne || academic.matricule}</dd>
          </>
        )}
      </dl>
      <div className="action-group">
        {openAdmin && <button className="secondary" onClick={openAdmin}>Gérer les comptes</button>}
        <button autoFocus className="secondary" onClick={close}>Fermer</button>
      </div>
    </dialog>
  );
}
