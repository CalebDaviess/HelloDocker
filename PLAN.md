# Project Plan — Product Catalog (DAT6005)

## Goal

Deliver a small, production-style **Product Catalog** web application (Java 25 + Quarkus REST API + responsive Web UI + PostgreSQL) supported by an end-to-end DevOps lifecycle covering planning, version control, automated builds and tests, containerisation, CI/CD release, cloud deployment, Kubernetes orchestration, and Prometheus/Grafana observability.

---

## User Stories & Acceptance Criteria

| ID | User Story | Acceptance Criteria | Status |
| --- | --- | --- | --- |
| **US-01** | As a store operator, I can view all catalog products in a web UI and via REST API so I can inspect inventory. | `GET /` serves the web UI (`200 OK`); `GET /api/products` returns JSON list; Swagger UI available at `/q/swagger-ui/`. | Done |
| **US-02** | As a store operator, I can create, update, and delete products with validation so invalid prices or stock counts are rejected. | `POST`, `PUT`, `DELETE /api/products` persist to PostgreSQL; invalid payloads return `400`; missing IDs return `404`. | Done |
| **US-03** | As a developer, I can run the full app + database locally with one command so environments stay consistent. | Multi-stage `Dockerfile` + `compose.yaml` start Quarkus and PostgreSQL with persistent volume (`product-catalog-data`). | Done |
| **US-04** | As a developer, every Git push triggers automated builds, unit/integration tests, and code-quality checks so defects are caught early. | GitHub webhook via ngrok triggers Jenkins `Jenkinsfile` (`mvn clean verify`, JUnit XML, JaCoCo, SonarQube Quality Gate) and publishes versioned Docker Hub images (`build-N`, `sha-<commit>`). | Done |
| **US-05** | As an operator, I can deploy a verified Docker Hub release to AWS EC2 servers reliably and roll back if needed. | `Jenkinsfile.deploy-ec2` (direct SSH to `webserver2` Elastic IP `16.171.204.44`) and `Jenkinsfile.deploy-ansible` + `ansible/deploy.yml` deploy a chosen `IMAGE_TAG` with automated API health checks. | Done |
| **US-06** | As an operator, I can orchestrate multiple app replicas with self-healing, load balancing, and persistent DB storage. | Kubernetes manifests in `kubernetes/` run 4 `phpapp` Pods across a 3-node cluster with readiness/liveness probes, `phpapp-service`, and persistent `postgres-pvc`. | Done |
| **US-07** | As an operator, I can monitor app health, HTTP traffic, errors, and JVM/DB metrics in real time. | Quarkus exports `/q/metrics`; Prometheus scrapes local Compose, Kubernetes, and EC2; Grafana auto-provisions the `Product Catalog Overview` dashboard and alert rules. | Done |

---

## DevOps Lifecycle Timeline

| Stage / Week | Deliverable | Key Tools |
| --- | --- | --- |
| **Weeks 1–2 (Plan & Code)** | Case study requirements, Quarkus REST API + UI, Git repo & commits | VS Code, Git, GitHub, Java 25, Quarkus |
| **Week 3 (Containerise)** | Multi-stage `Dockerfile`, `.dockerignore`, `compose.yaml` + PostgreSQL | Docker, Docker Compose, Docker Hub |
| **Weeks 5–7 (Build, Test & Release CI/CD)** | `Jenkinsfile`, JUnit 5 + REST Assured, JaCoCo, SonarQube Quality Gate, ngrok + GitHub webhook, Docker Hub image publish | Jenkins, Maven, JUnit 5, SonarQube, Nginx, ngrok |
| **Weeks 8–9 (Cloud Deploy & IaC)** | AWS EC2 (`webserver2` static Elastic IP), SSH pipeline (`Jenkinsfile.deploy-ec2`), multi-host Ansible (`ansible/deploy.yml`) | AWS EC2, Elastic IP, Jenkins SSH Agent, Ansible |
| **Week 10 (Orchestrate & Operate)** | 3-node `kind` cluster, 4-replica Deployment, Service, Probes, Secret, PVC, rolling update/rollback | Kubernetes (`kubectl`, `kind`), VS Code auto port-forward |
| **Post-Week 10 (Monitor & Feedback)** | `/q/metrics`, Prometheus multi-target scraping, auto-provisioned Grafana dashboard + error/down alerting | Micrometer, Prometheus, Grafana |
