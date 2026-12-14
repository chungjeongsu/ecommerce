from domain.session import SessionStatus
from infrastructure.persistence.sqlite_session_repository import (SQLiteSessionRepository)


class CompleteSessionUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id):
        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))

            if session.status == SessionStatus.COMPLETED:
                return

            session.change_status_to_completed()
            repository.save(session)


    # 값 검증===============================================
    def _validate_session(self, session):
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        return session