from harness.domain.task import Task


class SQLiteTaskRepository:
    def __init__(self, connection):
        self._connection = connection

    def list_tasks(self, session_id):
        rows = self._connection.execute(
            "SELECT * FROM task WHERE session_id = ? ORDER BY id", (session_id,)
        ).fetchall()
        dependencies = {}
        for row in self._connection.execute(
            "SELECT task_id, depends_on_id FROM task_dependency WHERE session_id = ?", (session_id,)
        ):
            dependencies.setdefault(row["task_id"], []).append(row["depends_on_id"])
        return [
            Task.load(
                row["id"], row["session_id"], row["title"], row["status"],
                row["plan_hash"], dependencies.get(row["id"], ()),
                row["pr_number"], row["branch"],
            ) for row in rows
        ]

    def get_task(self, session_id, task_id):
        return next((task for task in self.list_tasks(session_id) if task.id == task_id), None)

    def is_approved(self, session_id):
        row = self._connection.execute(
            "SELECT COUNT(*) AS total, SUM(implementation_approved) AS approved "
            "FROM task WHERE session_id = ?", (session_id,)
        ).fetchone()
        return row["total"] > 0 and row["approved"] == row["total"]

    def add_tasks(self, tasks):
        self._connection.executemany(
            "INSERT INTO task (id, session_id, title, status) VALUES (?, ?, ?, ?)",
            [(task.id, task.session_id, task.title, task.status.value) for task in tasks],
        )
        self._connection.executemany(
            "INSERT INTO task_dependency (session_id, task_id, depends_on_id) VALUES (?, ?, ?)",
            [
                (task.session_id, task.id, dependency)
                for task in tasks for dependency in task.dependencies
            ],
        )

    def save_task(self, task):
        self._connection.execute(
            "UPDATE task SET status = ?, plan_hash = ?, pr_number = ?, branch = ? "
            "WHERE session_id = ? AND id = ?",
            (task.status.value, task.plan_hash, task.pr_number, task.branch, task.session_id, task.id),
        )

    def approve_implementation(self, session_id):
        self._connection.execute(
            "UPDATE task SET implementation_approved = 1 WHERE session_id = ?", (session_id,)
        )
