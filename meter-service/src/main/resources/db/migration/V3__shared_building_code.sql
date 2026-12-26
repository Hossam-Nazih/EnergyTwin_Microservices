-- code is the building type (A or B), so several buildings can share it
ALTER TABLE building ADD COLUMN type_code VARCHAR(10);
UPDATE building SET type_code = code;
ALTER TABLE building DROP COLUMN code;
ALTER TABLE building RENAME COLUMN type_code TO code;
ALTER TABLE building ALTER COLUMN code SET NOT NULL;
