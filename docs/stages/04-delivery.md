# Stage 4: packaging and CI

Goal: anyone can run the full stack with one command, and every push is built and tested.

- Multi-stage `Dockerfile`. The build stage caches Maven dependencies in their own layer; the runtime stage is a
  JRE image running as a non-root user, with the jar unpacked into Spring Boot layers (dependencies, loader,
  application), so a code change only rebuilds the last small layer.
- `compose.yaml` has two modes. `docker compose up` starts just Postgres for development, and
  `docker compose --profile app up --build` runs the API as well, waiting until Postgres reports healthy.
- Actuator exposes `health` with liveness/readiness probes, and the container `HEALTHCHECK` uses readiness.
- GitHub Actions (`.github/workflows/ci.yml`) runs `./mvnw verify` (Testcontainers works on the hosted runner
  because Docker is already there) and builds the image.

Checked by hand before tagging: the compose stack comes up healthy, a user can register and create a knowledge
base through it, and an unauthenticated call gets a 401.
