ALTER TABLE users DROP CONSTRAINT ck_users_role;
ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('STUDENT','TEACHER','ADMIN','SUPERADMIN'));
ALTER TABLE users DROP CONSTRAINT ck_users_active_profile;
ALTER TABLE users ADD CONSTRAINT ck_users_active_profile CHECK (
    status <> 'ACTIF' OR role IN ('ADMIN','SUPERADMIN')
    OR (role = 'STUDENT' AND cne IS NOT NULL) OR (role = 'TEACHER' AND matricule IS NOT NULL)
);
-- The unique email constraint limits the bootstrap identity to one row.
ALTER TABLE users ADD CONSTRAINT ck_users_superadmin_identity CHECK (
    role <> 'SUPERADMIN' OR (email = 'superadmin@usms.ac.ma' AND status = 'ACTIF')
);
