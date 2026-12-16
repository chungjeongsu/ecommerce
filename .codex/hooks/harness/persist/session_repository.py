from abc import ABC, abstractmethod
from harness.domain.session import Session


class SessionRepository(ABC):

    @abstractmethod
    def save(self, session: Session) -> None:
        pass

    @abstractmethod
    def find_by_id(self, session_id: str) -> Session | None:
        pass
