from harness.domain.session import Session
from harness.domain.task import Task


class SQLiteSessionRepository:
    def __init__(self, connection):
        self._connection = connection

    def save(self, session: Session):
        self._save_session(session)
        tasks = session.tasks
        self._delete_tasks(session.id)
        self._save_tasks(tasks)
        self._save_dependencies(tasks)

    def find_by_id(self, session_id: str):
        row = self._connection.execute(
            "SELECT * FROM session WHERE id = ?",
            (session_id,)
        ).fetchone()

        if row is None:
            return None

        tasks = self._find_tasks(session_id)

        return Session.load(
            row["id"],
            row["title"],
            row["implementation_approved"],
            tasks
        )


    # Session 저장==========================================

    def _save_session(self, session):
        columns = {row["name"] for row in self._connection.execute("PRAGMA table_info(session)")}
        if "status" in columns:  # 기존 DB의 NOT NULL 열과 호환
            self._connection.execute("""
                INSERT INTO session (id, title, status, implementation_approved)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    title = excluded.title,
                    implementation_approved = excluded.implementation_approved
            """, (session.id, session.title, "IMPLEMENTATION" if session.implementation_approved else "PLANNING", int(session.implementation_approved)))
        else:
            self._connection.execute("""
                INSERT INTO session (id, title, implementation_approved)
                VALUES (?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    title = excluded.title,
                    implementation_approved = excluded.implementation_approved
            """, (session.id, session.title, int(session.implementation_approved)))


    # Task 저장=============================================

    def _delete_tasks(self, session_id):
        self._connection.execute(
            "DELETE FROM task WHERE session_id = ?",
            (session_id,)
        )

    def _save_tasks(self, tasks):
        self._connection.executemany("""
            INSERT INTO task
                (id, session_id, title, status, plan_hash, pr_number, branch)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """, [
            (
                task.id,
                task.session_id,
                task.title,
                task.status.value,
                task.plan_hash,
                task.pr_number,
                task.branch
            )
            for task in tasks
        ])

    def _save_dependencies(self, tasks):
        self._connection.executemany("""
            INSERT INTO task_dependency
                (session_id, task_id, depends_on_id)
            VALUES (?, ?, ?)
        """, [
            (task.session_id, task.id, dependency_id)
            for task in tasks
            for dependency_id in task.dependencies
        ])


    # Task 복원=============================================

    def _find_tasks(self, session_id):
        rows = self._connection.execute(
            "SELECT * FROM task WHERE session_id = ?",
            (session_id,)
        ).fetchall()

        dependencies = self._find_dependencies(session_id)

        return [
            Task.load(
                row["id"],
                row["session_id"],
                row["title"],
                row["status"],
                row["plan_hash"],
                dependencies.get(row["id"], ()),
                row["pr_number"],
                row["branch"],
            )
            for row in rows
        ]

    def _find_dependencies(self, session_id):
        rows = self._connection.execute(
            "SELECT * FROM task_dependency WHERE session_id = ?",
            (session_id,)
        ).fetchall()

        dependency_map = {}

        for row in rows:
            dependency_map.setdefault(
                row["task_id"], []
            ).append(row["depends_on_id"])

        return dependency_map
