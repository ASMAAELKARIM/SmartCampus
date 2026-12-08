-- SC-50 : rôle Technicien (cahier des charges, section 3). Comme un administrateur,
-- un technicien n'a pas de profil académique (CNE / matricule).
ALTER TABLE users DROP CONSTRAINT ck_users_role;
ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('STUDENT','TEACHER','ADMIN','SUPERADMIN','TECHNICIAN'));
ALTER TABLE users DROP CONSTRAINT ck_users_active_profile;
ALTER TABLE users ADD CONSTRAINT ck_users_active_profile CHECK (
    status <> 'ACTIF' OR role IN ('ADMIN','SUPERADMIN','TECHNICIAN')
    OR (role = 'STUDENT' AND cne IS NOT NULL) OR (role = 'TEACHER' AND matricule IS NOT NULL)
);
