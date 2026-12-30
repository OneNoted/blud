CREATE TABLE reports(code TEXT PRIMARY KEY, time INTEGER, size INTEGER, body TEXT);
CREATE INDEX newest ON reports(time);
CREATE TABLE quota(id TEXT PRIMARY KEY, expires INTEGER, n INTEGER);
