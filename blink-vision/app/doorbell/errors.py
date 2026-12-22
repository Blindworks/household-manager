"""Errors of the doorbell package."""


class PushError(RuntimeError):
    """Something in the push chain (Google or Blink) failed; retried with backoff."""


class ApiError(PushError):
    def __init__(self, status: int):
        super().__init__(f"HTTP {status}")
        self.status = status


class PushLoginRejected(PushError):
    """Google rejected the Android transport identity; a new one is registered."""


class LiveBusyError(RuntimeError):
    """The live view of this camera is already in use."""
