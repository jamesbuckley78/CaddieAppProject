-- GDPR subject access request: everything held about one person, found by their phone number
-- (digits only, as stored: '0871234567'). Run from the project folder in PowerShell, then send the
-- caddie export.txt (it leaves out their password hash and push token):
--
--   "SET @phone = '0871234567';" + (Get-Content scripts\export-caddie.sql -Raw) | docker exec -i caddie-mysql mysql -t -ucaddie -pchange-me caddie > export.txt
--
-- Read-only: it changes nothing.

SET @user = (SELECT id FROM users WHERE phone = @phone);
SET @name = (SELECT name FROM users WHERE id = @user);
SET @caddie = (SELECT id FROM caddies WHERE user_id = @user);

SELECT 'Account' AS section;
SELECT name, phone, role, active, created_at, left_at, must_change_password FROM users WHERE id = @user;
SELECT grade, is_priority, list_position FROM caddies WHERE id = @caddie;

SELECT 'Days checked in' AS section;
SELECT * FROM attendance WHERE caddie_id = @caddie ORDER BY date;
SELECT * FROM queue_entries WHERE caddie_id = @caddie ORDER BY date;

SELECT 'Bags carried' AS section;
SELECT * FROM loops WHERE caddie_id = @caddie ORDER BY date, id;

SELECT 'Not coming in requests' AS section;
SELECT * FROM absences WHERE caddie_id = @caddie ORDER BY date;

SELECT 'Issue reports' AS section;
SELECT * FROM issue_reports WHERE caddie_id = @caddie ORDER BY created_at;

-- Entries name the caddie (not their id), so a namesake's entries can show up too: check before sending
SELECT 'Audit log (admin actions about them, or by them if an admin)' AS section;
SELECT created_at, action, before_state, after_state FROM audit_log
WHERE admin_id = @user
   OR JSON_UNQUOTE(JSON_EXTRACT(before_state, '$.caddie')) = @name
   OR JSON_UNQUOTE(JSON_EXTRACT(after_state, '$.caddie')) = @name
ORDER BY created_at;
