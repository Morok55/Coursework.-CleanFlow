CREATE UNIQUE INDEX categories_name_lower_idx ON categories (lower(name));

CREATE TABLE demo_state (
    id integer PRIMARY KEY CHECK (id = 1),
    seeded_at timestamptz NOT NULL DEFAULT current_timestamp
);
