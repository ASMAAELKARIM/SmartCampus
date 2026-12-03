ALTER TABLE reservation_mail ADD COLUMN evenement VARCHAR(24);
UPDATE reservation_mail SET evenement = CASE WHEN annulation THEN 'PRIORITE' ELSE 'CONFIRMATION' END;
ALTER TABLE reservation_mail ALTER COLUMN evenement SET NOT NULL;
-- The V9 unique key remains on historical rows. New events use evenement and
-- leave the legacy column NULL, allowing successive edits to one reservation.
ALTER TABLE reservation_mail ALTER COLUMN annulation DROP NOT NULL;
ALTER TABLE reservation_mail RENAME COLUMN annulation TO legacy_annulation;
