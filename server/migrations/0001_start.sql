-- A class is known only by a hash of the token its teacher's phone made up.
CREATE TABLE classes (
  id TEXT PRIMARY KEY,
  created INTEGER NOT NULL,
  seen INTEGER NOT NULL,
  rzp_key TEXT,
  rzp_secret TEXT          -- locked with VAULT
) STRICT;

-- One row per connected student. `pass` is their slice of the class, locked on the teacher's phone
-- with a key this server never has.
CREATE TABLE students (
  key TEXT PRIMARY KEY,    -- hash of the student's token
  class TEXT NOT NULL,
  id TEXT NOT NULL,
  pass TEXT NOT NULL,
  at INTEGER NOT NULL
) STRICT;
CREATE INDEX students_class ON students (class);

-- What teachers' phones have to hear about, in order.
CREATE TABLE events (
  seq INTEGER PRIMARY KEY AUTOINCREMENT,
  class TEXT NOT NULL,
  student TEXT NOT NULL,
  id TEXT NOT NULL,
  kind TEXT NOT NULL CHECK (kind IN ('claim', 'paid')),
  body TEXT NOT NULL,      -- a claim is locked; a paid one says what Razorpay said
  at INTEGER NOT NULL,
  UNIQUE (class, id)
) STRICT;
CREATE INDEX events_class ON events (class, seq);

CREATE TABLE orders (
  id TEXT PRIMARY KEY,
  class TEXT NOT NULL,
  student TEXT NOT NULL,
  key TEXT NOT NULL,       -- the student's key, to tell their phone
  amount INTEGER NOT NULL, -- rupees
  test INTEGER NOT NULL,
  link TEXT NOT NULL,      -- Razorpay's id for the payment link
  url TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'paid', 'closed')),
  payment TEXT,
  created INTEGER NOT NULL,
  paid_at INTEGER,
  next INTEGER NOT NULL    -- when the timer should ask Razorpay again
) STRICT;
CREATE INDEX orders_student ON orders (key, status);
CREATE INDEX orders_open ON orders (next) WHERE status = 'open';

CREATE TABLE limits (
  what TEXT NOT NULL,
  day INTEGER NOT NULL,
  n INTEGER NOT NULL,
  PRIMARY KEY (what, day)
) STRICT;
