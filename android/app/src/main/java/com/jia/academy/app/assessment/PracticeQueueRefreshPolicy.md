# PracticeQueueRefreshPolicy

M3 Android domain policy. The policy is deterministic, offline-safe and does not perform network or database writes. Repository and worker layers must persist acknowledgements before removing queued events.
