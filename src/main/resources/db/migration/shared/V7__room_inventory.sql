ALTER TABLE rooms ADD COLUMN batiment VARCHAR(100);
ALTER TABLE rooms ADD COLUMN accessible_pmr BOOLEAN;
ALTER TABLE rooms DROP CONSTRAINT uk_rooms_nom;
ALTER TABLE rooms ADD CONSTRAINT uk_rooms_batiment_nom UNIQUE NULLS NOT DISTINCT (batiment, nom);
