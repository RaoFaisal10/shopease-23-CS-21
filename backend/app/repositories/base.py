"""Internal base for future feature-specific repositories, not an HTTP proxy."""
from app.database.firebase import FirebaseGateway


class FirestoreRepository:
    def __init__(self, gateway: FirebaseGateway):
        self.gateway = gateway

    @property
    def db(self):
        return self.gateway.firestore()

    @property
    def timeout(self) -> float:
        return self.gateway.settings.firestore_timeout_seconds
