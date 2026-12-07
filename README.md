# Product Catalog

A product catalog with a web UI and REST API, backed by PostgreSQL.

## Quick start

You need Git and Docker Desktop. Start Docker Desktop, then open PowerShell and
run:

```powershell
git clone https://github.com/CalebDaviess/HelloDocker.git
cd HelloDocker
docker compose up --build -d
```

This builds and starts the app and its PostgreSQL database. The first build may
take a few minutes.

| Open | URL |
| --- | --- |
| Catalog | <http://localhost:8083> |
| API documentation | <http://localhost:8083/q/swagger-ui/> |

Check that the containers are running:

```powershell
docker compose ps
```

Stop the app without deleting its database:

```powershell
docker compose down
```

The database is kept when you stop the app. **Do not** use `docker compose down
-v` unless you intend to permanently delete its data.

## Nginx login (optional)

The direct local URL at <http://localhost:8083> does not require a login. The
optional Nginx gateway at <http://localhost:8082> protects the catalog with
Basic Auth.

To create or replace the gateway login, run:

```powershell
.\set-catalog-auth.ps1
```

When prompted, choose a username (we recommend `catalog-user`) and enter a
private password when Docker asks for it. Use these same values at the Nginx
login prompt:

| Login field | Value |
| --- | --- |
| Username | The username you chose (recommended: `catalog-user`) |
| Password | The private password you entered during setup; there is no shared default |

The login hash is kept in the Git-ignored `.secrets/catalog.htpasswd` file, not
in this README or the repository.

The gateway is part of the full local development stack. Its startup
instructions and prerequisites are in the [project reference](PROJECT-REFERENCE.md#start-the-complete-local-stack).

## More information

| Document | Contents |
| --- | --- |
| [PLAN.md](PLAN.md) | User stories, acceptance criteria, and week-by-week DevOps delivery timeline |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Overview of all hosting layers, what each layer can access, and how this compares to real-world AWS practice |
| [PROJECT-REFERENCE.md](PROJECT-REFERENCE.md) | Java development, API details, tests, local Jenkins, SonarQube, ngrok, and local Compose deployment |
| [DEPLOY-NOTES.md](DEPLOY-NOTES.md) | How localhost, ngrok, Jenkins CI, and AWS EC2 fit together, the Week 9 Jenkins + Ansible AWS deployment guide, and [local Kubernetes setup](DEPLOY-NOTES.md#local-kubernetes-setup-docker-desktop-kind) |


## System architecture

```mermaid
flowchart TD
    Dev["Developer (VS Code & Git)"] -->|"git push main"| GH["GitHub Repository (HelloDocker)"]

    subgraph PublicAccess["Public Gateway & Webhook"]
        GH -->|"Push webhook"| Ngrok["ngrok HTTPS Tunnel"]
        User["Public User"] -->|"HTTPS"| Ngrok
        Ngrok --> Nginx["Nginx Gateway (:8082) - Basic Auth UI + Webhook Route"]
    end

    subgraph CI["CI/CD & Quality (Local Docker)"]
        Nginx -->|"/github-webhook/"| Jenkins["Jenkins Controller (:8084)"]
        Jenkins --> Agent["Java 25 Maven Agent (Compile, 7 Tests, JaCoCo)"]
        Agent --> Sonar["SonarQube (:9000) - Quality Gate"]
        Jenkins -->|"Push build-N & sha-tags"| Hub["Docker Hub (calebdavies03/hellodocker)"]
    end

    subgraph Hosting["Hosting & Deployment Targets"]
        Compose["Docker Compose (:8081 / :8083) + Local PostgreSQL"]
        K8s["Local Kubernetes (kind 3-node) - 4 phpapp Pods + Secret + PVC (:8080)"]
        EC2["AWS EC2 webserver2 (16.171.204.44:5000) + Ansible (webserver3/4)"]
    end

    Nginx -->|"Basic Auth UI/API"| Compose
    Dev -->|"docker compose up"| Compose
    Hub -->|"Pull verified image"| K8s
    Hub -->|"Pull verified image"| EC2
    Jenkins -->|"SSH / Ansible deploy"| EC2

    subgraph Monitoring["Observability & Feedback"]
        Prom["Prometheus (:9090) - Scrapes /q/metrics"]
        Grafana["Grafana (:3000) - Dashboard & Down Alerts"]
        Prom --> Grafana
    end

    Compose -.->|"/q/metrics"| Prom
    K8s -.->|"/q/metrics"| Prom
    EC2 -.->|"/q/metrics"| Prom
```

### How it all fits together

Code changes are developed locally in VS Code, tested with Docker Compose (`:8083` standalone or `:8081` in the full dev stack), and pushed to the `main` branch on GitHub. GitHub sends a webhook through ngrok and the local Nginx gateway (`:8082`)—which also protects public catalog access with Basic Auth without exposing Jenkins—to trigger the Jenkins pipeline (`:8084`). Jenkins runs Maven unit and integration tests inside a Java 25 Docker agent, verifies code coverage and quality against SonarQube (`:9000`), and publishes a versioned image (`build-N` and `sha-<commit>`) to Docker Hub (`calebdavies03/hellodocker`). That same verified image is promoted across the deployment targets: Jenkins deploys it over SSH or Ansible to AWS EC2 (`16.171.204.44:5000`), while local Kubernetes (`kind` 3-node cluster, forwarded on `:8080`) runs four load-balanced, self-healing replicas backed by a Kubernetes Secret and persistent PostgreSQL volume. Finally, Prometheus (`:9090`) scrapes `/q/metrics` from Docker Compose, Kubernetes, and AWS EC2 into Grafana (`:3000`), giving live visibility into HTTP traffic, errors, latency, JVM health, database connections, and automated downtime alerts across every environment.
