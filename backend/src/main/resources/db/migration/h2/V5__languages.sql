-- Change 6: Marathi and Hindi. The student's chosen language, and the translatable form of automatic notifications.
ALTER TABLE students ADD COLUMN language VARCHAR(5);
ALTER TABLE notifications ADD COLUMN i18n VARCHAR(32600);
