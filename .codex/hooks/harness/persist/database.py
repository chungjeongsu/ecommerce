import sqlite3
from pathlib import Path
from contextlib import contextmanager, closing


class Database:
    def __init__(self, path):
        self._path = path

    def initialize(self):
        schema = Path(__file__).with_name("schema.sql")

        with closing(self._connect()) as connection:
            connection.executescript(schema.read_text(encoding="utf-8"))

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