"""Reports the same key (person) at most once per time window.

The window is measured on the recording time of the clips, not on the wall
clock: a backlog of old clips is analysed within minutes and would otherwise
collapse into a single entry."""


class Cooldown:
    def __init__(self, seconds: float):
        self._seconds = seconds
        self._last: dict[str, float] = {}

    def allow(self, key: str, at: float) -> bool:
        last = self._last.get(key)
        if last is not None and abs(at - last) < self._seconds:
            return False
        self._last[key] = at
        return True
