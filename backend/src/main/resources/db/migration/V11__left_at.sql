-- When someone left the club, so the nightly data-retention job (common/DataRetention) can
-- anonymise them a set time later. The job fills it in for new leavers and clears it for anyone
-- brought back. People who have already left start counting from today.
ALTER TABLE users ADD COLUMN left_at DATETIME NULL;
UPDATE users SET left_at = NOW() WHERE active = FALSE;
