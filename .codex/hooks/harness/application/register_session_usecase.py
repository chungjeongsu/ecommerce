from domain.session import Session
from infrastructure.persistence.sqlite_session_repository import (SQLiteSessionRepository)

class RegisterSessionUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, title):
        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id(session_id)
            if session is not None:
                return session

            session = Session.create(session_id, title)
            repository.save(session)
            return session