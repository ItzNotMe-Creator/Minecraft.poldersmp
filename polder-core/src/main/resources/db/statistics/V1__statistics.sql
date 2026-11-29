CREATE TABLE statistics_schema(version INTEGER PRIMARY KEY);
INSERT INTO statistics_schema VALUES(1);
CREATE TABLE statistics_players(player TEXT PRIMARY KEY,name TEXT NOT NULL,kills INTEGER NOT NULL DEFAULT 0,deaths INTEGER NOT NULL DEFAULT 0,streak INTEGER NOT NULL DEFAULT 0,best INTEGER NOT NULL DEFAULT 0);
CREATE INDEX statistics_name ON statistics_players(name COLLATE NOCASE);
CREATE TABLE statistics_deaths(id TEXT PRIMARY KEY,victim TEXT NOT NULL,killer TEXT,created INTEGER NOT NULL,counted INTEGER NOT NULL);
CREATE INDEX statistics_pair ON statistics_deaths(killer,victim,created);
CREATE TABLE statistics_weapons(player TEXT NOT NULL,weapon TEXT NOT NULL,created INTEGER NOT NULL,PRIMARY KEY(player,weapon));
