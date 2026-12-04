# Secure coding-practice execution: threat model and delivery boundary

**Status:** Architecture proposal and mock-backed MVP contract. No untrusted submission is executed by the Spring Boot application process.

## Security objective

Allow learners to submit Java solutions for automated assessment without granting submitted code access to application credentials, learner data, the host filesystem, internal networks, other tenants, or the runner control plane. Correctness feedback must not reveal hidden test cases.

## Threat model

| Threat | Example | Required control |
|---|---|---|
| Host escape | Compiler/runtime exploit reaches the runner host | Disposable microVM or hardened sandbox runtime; patched immutable images; no privileged containers |
| Filesystem access | Submission reads mounted secrets or another run's files | Per-run ephemeral filesystem; read-only image; isolated tmpfs workspace; no host mounts |
| Network pivot | Code probes databases, metadata endpoints or internal services | No network namespace egress; deny DNS; block loopback/host gateway; no cloud metadata route |
| Resource exhaustion | Infinite loop, fork bomb, huge output or memory allocation | CPU, wall-clock, memory, process, file-size and stdout/stderr limits enforced outside the guest |
| Hidden-test disclosure | Learner infers private cases from logs or errors | Separate public/hidden tests; return normalized result categories; never return hidden input or expected output |
| Cross-tenant access | Run ID or artifact ID is guessed | Tenant-bound authorization on every read/write; random IDs; object-store prefixes and keys scoped to run |
| Runner compromise | Malicious dependency or crafted source targets toolchain | No arbitrary dependency downloads; pinned compiler image; signed images; restricted syscall profile |
| Queue abuse | Many submissions starve other learners | Per-user and per-academy quotas, bounded queue, admission control and fair scheduling |
| Data leakage | Source or output appears in telemetry | Redacted structured logs; short retention; explicit privacy policy; access-audited artifact retrieval |

## Execution architecture

1. The API authenticates the learner, verifies academy membership and exercise availability, applies quota/rate limits, stores a submission record and enqueues a job.
2. A separate scheduler assigns the job to an isolated runner pool. The API service never invokes a compiler, shell, ProcessBuilder, or runtime for learner code.
3. Each run receives only the source archive, a pinned Java toolchain image, public test metadata and a short-lived run-scoped capability. It receives no database credentials, API tokens, cloud identity or network access.
4. The sandbox enforces CPU, memory, process count, wall-clock, file size and output caps independently of code-level checks.
5. The runner returns a signed, bounded result envelope. The API validates run identity and state transition before persisting normalized results.
6. The learner receives public diagnostics and rubric feedback only. Hidden tests are represented by aggregate pass/fail counts and never returned as source, input or expected output.

## Required isolation profile

- Prefer a disposable microVM boundary for production. A container-only implementation requires an explicit security review and a hardened runtime such as gVisor/Kata with a dedicated node pool.
- Non-root UID/GID; all Linux capabilities dropped; no_new_privileges; seccomp allow-list; read-only root filesystem; no host PID/IPC/network namespaces; no hostPath mounts.
- Network egress denied at the node and workload layers. Do not rely only on application firewall code.
- Per-run cgroup quotas and hard termination from the host supervisor. Kill the entire process group on timeout.
- Immutable, digest-pinned images; controlled toolchain updates; software bill of materials and vulnerability scanning.
- Runner nodes carry no production secrets or workload identity that can access production resources.
- Results and source artifacts are encrypted at rest, tenant-scoped, size-limited and subject to documented retention/deletion.

## Mock-backed MVP boundary

Until the isolated runner infrastructure and security acceptance tests exist, the product may implement:
- exercise catalogue and versioned starter code;
- submission creation with source-size/language validation;
- states QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED;
- a deterministic mock evaluator available only in local/test environments;
- learner history and normalized rubric-result rendering.

The mock evaluator must be impossible to enable in production configuration. Production submission execution remains disabled until runner isolation, network denial, quota enforcement, hidden-test confidentiality, artifact retention and penetration-test gates pass. Never present a mock result as a real code execution result.

## Release gates

- Threat-model review signed by security owner.
- Sandbox escape and network-isolation tests run against the actual production runner image.
- Timeout, memory, process, output and queue quota tests.
- Hidden-test non-disclosure tests for success, compile error, runtime error and timeout.
- Cross-user and cross-academy authorization tests for submission, result, cancellation and artifact access.
- Runner image pinning, SBOM, vulnerability scan and rollback procedure.
- Production kill switch and auditable operational runbook.
