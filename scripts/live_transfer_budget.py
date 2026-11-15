"""Finite lifetime of the runner-owned peer; each code still has a 30s handoff."""
import time

MAX_SESSION_SECONDS = 120 * 60


class PeerBudget:
    def __init__(self, seconds, clock=time.monotonic):
        if not 1 <= seconds <= MAX_SESSION_SECONDS:
            raise ValueError(f"Peer lifetime must be between 1 and {MAX_SESSION_SECONDS} seconds")
        self.clock = clock
        self.end = clock() + seconds

    def accepting(self):
        return self.before(self.end)

    def handoff_deadline(self):
        return min(self.end, self.clock() + 30)

    def before(self, deadline):
        return self.clock() < deadline
