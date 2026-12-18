CREATE TABLE IF NOT EXISTS session (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    implementation_approved INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS task (
    id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    title TEXT NOT NULL,
    status TEXT NOT NULL,
    plan_hash TEXT,
    pr_number INTEGER,
    branch TEXT,

    PRIMARY KEY (session_id, id),
    FOREIGN KEY (session_id) REFERENCES session(id)
    ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS task_dependency (
    session_id TEXT NOT NULL,
    task_id TEXT NOT NULL,
    depends_on_id TEXT NOT NULL,

    PRIMARY KEY (session_id, task_id, depends_on_id),
    FOREIGN KEY (session_id, task_id) REFERENCES task(session_id, id) ON DELETE CASCADE,
    FOREIGN KEY (session_id, depends_on_id) REFERENCES task(session_id, id) ON DELETE CASCADE,
    CHECK (task_id != depends_on_id)
);
