import sqlite3
from pathlib import Path
from contextlib import contextmanager, closing


class Database:
    def __init__(self):
        self._path = Path(__file__).resolve().parents[4] / ".codex" / "state" / "sessions.sqlite3"

    def initialize(self):
        self._path.parent.mkdir(parents=True, exist_ok=True)
        schema = Path(__file__).with_name("schema.sql")

        with closing(self._connect()) as connection:
            if connection.execute("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'session'").fetchone():
                self._migrate_legacy_session(connection, schema)
            else:
                connection.executescript(schema.read_text(encoding="utf-8"))
            columns = {row["name"] for row in connection.execute("PRAGMA table_info(task)")}
            if "pr_number" not in columns:
                connection.execute("ALTER TABLE task ADD COLUMN pr_number INTEGER")
            if "branch" not in columns:
                connection.execute("ALTER TABLE task ADD COLUMN branch TEXT")
            if "implementation_approved" not in columns:
                connection.execute("ALTER TABLE task ADD COLUMN implementation_approved INTEGER NOT NULL DEFAULT 0")

    def _migrate_legacy_session(self, connection, schema):
        connection.execute("PRAGMA foreign_keys = OFF")
        connection.execute("BEGIN IMMEDIATE")
        try:
            sessions = {
                row["id"]: row for row in connection.execute("SELECT * FROM session")
            }
            task_rows = [dict(row) for row in connection.execute("SELECT * FROM task")]
            dependencies = [tuple(row) for row in connection.execute(
                "SELECT session_id, task_id, depends_on_id FROM task_dependency"
            )]
            connection.execute("DROP TABLE task_dependency")
            connection.execute("DROP TABLE task")
            connection.execute("DROP TABLE session")
            for statement in schema.read_text(encoding="utf-8").split(";"):
                if statement.strip():
                    connection.execute(statement)
            for task in task_rows:
                session = sessions[task["session_id"]]
                approved = session["implementation_approved"] if "implementation_approved" in session.keys() else (
                    session["status"] in ("IMPLEMENTATION", "COMPLETED")
                )
                connection.execute(
                    "INSERT INTO task (id, session_id, title, status, plan_hash, pr_number, branch, implementation_approved) "
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    (task["id"], task["session_id"], task["title"], task["status"], task["plan_hash"],
                     task.get("pr_number"), task.get("branch"), int(approved)),
                )
            connection.executemany(
                "INSERT INTO task_dependency (session_id, task_id, depends_on_id) VALUES (?, ?, ?)",
                dependencies,
            )
            connection.commit()
        except BaseException:
            connection.rollback()
            raise
        finally:
            connection.execute("PRAGMA foreign_keys = ON")

    @contextmanager
    def transaction(self):
        with closing(self._connect()) as connection:
            connection.execute("BEGIN IMMEDIATE")

            try:
                yield connection
                connection.commit()
            except BaseException:
                connection.rollback()
                raise

    def _connect(self):
        connection = sqlite3.connect(self._path, timeout=5, isolation_level=None)
        connection.row_factory = sqlite3.Row
        connection.execute("PRAGMA foreign_keys = ON")
        return connection
