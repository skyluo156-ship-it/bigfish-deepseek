CREATE TABLE fish_connections (
  site_user TEXT PRIMARY KEY NOT NULL,
  box TEXT NOT NULL,
  mode TEXT NOT NULL CHECK (mode IN ('flash','pro')),
  changed TEXT NOT NULL
);
