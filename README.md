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
flowchart LR
    subgraph DevEnv["1. Dev (Local Docker Compose)"]
        Dev["Developer (VS Code & Git)"]
        Compose["Docker Compose (:8081 / :8083) - Local build + product-catalog-data DB"]
        Nginx["Nginx Gateway (:8082) - Basic Auth UI + Webhook Route"]
        Ngrok["ngrok HTTPS Tunnel"]
        Dev -->|"docker compose up --build"| Compose
        Ngrok --> Nginx
        Nginx -->|"Basic Auth UI/API"| Compose
    end

    subgraph CI["2. CI, Quality & Release"]
        GH["GitHub Repository (HelloDocker main)"]
        Jenkins["Jenkins CI (:8084)"]
        Agent["Java 25 Maven Agent (7 Tests + JaCoCo)"]
        Sonar["SonarQube (:9000) - Quality Gate (100% cov)"]
        Hub["Docker Hub (calebdavies03/hellodocker:build-6)"]
        Dev -->|"git push main"| GH
        GH -->|"Push webhook"| Ngrok
        Nginx -->|"/github-webhook/"| Jenkins
        Jenkins --> Agent
        Agent --> Sonar
        Jenkins -->|"Push build-N & sha tags"| Hub
    end

    subgraph QA["3. QA / UAT (Local Kubernetes)"]
        K8s["kind 3-Node Cluster (:8080) - 4 phpapp Pods + Secret + postgres-pvc DB"]
        Hub -->|"Pull verified tag (build-6)"| K8s
    end

    subgraph Prod["4. Production (AWS EC2 + Ansible)"]
        EC2["AWS EC2 webserver2 (16.171.204.44:5000) + Ansible (webserver3/4) + EC2 DB"]
        Hub -->|"Pull promoted IMAGE_TAG"| EC2
        Jenkins -->|"SSH / Ansible deploy"| EC2
    end

    subgraph Obs["5. Monitor & Alerting"]
        Prom["Prometheus (:9090) - Scrapes /q/metrics"]
        Grafana["Grafana (:3000) - 10-Panel Dashboard & Down Alerts"]
        Prom --> Grafana
    end

    Compose -.->|"/q/metrics"| Prom
    K8s -.->|"/q/metrics"| Prom
    EC2 -.->|"/q/metrics"| Prom
```

### How the Dev -> QA/UAT -> Production flow works

Each environment runs an isolated copy of the Product Catalog with its own PostgreSQL volume so data and releases stay cleanly separated:

| Stage | Environment | URL | Image Source | Database Volume |
| --- | --- | --- | --- | --- |
| **Dev** | Local Docker Compose (+ optional Nginx `:8082` / ngrok) | `http://localhost:8081` *(or `8083`)* | Local working files (`build: .`) | `product-catalog-data` (Compose) |
| **QA / UAT** | Local Kubernetes (`kind` 3-node cluster) | `http://localhost:8080` *(port-forward)* | CI-verified Docker Hub tag (`build-6`) | `postgres-pvc` (`1Gi` PVC + `postgres-secret`) |
| **Prod** | AWS EC2 (`webserver2` + Ansible `webserver3`/`4`) | `http://16.171.204.44:5000` | Promoted Docker Hub `IMAGE_TAG` | `product-catalog-data` (EC2) |

Code changes are built and tested locally in **Dev** (`compose.yaml`, optionally shared publicly behind Basic Auth on `:8082` via ngrok) and pushed to `main` on GitHub. GitHub fires a push webhook through ngrok and Nginx (`/github-webhook/`) to trigger **Jenkins** (`:8084`), which runs 7 automated JUnit and REST Assured tests in an isolated Java 25 Maven Docker agent, checks 100% coverage and code quality against **SonarQube** (`:9000`), and publishes immutable versioned images (`build-N` and `sha-<commit>`) to **Docker Hub** (`calebdavies03/hellodocker`). That verified image is first promoted to **QA/UAT** on the 3-node local **Kubernetes** cluster (`:8080`, 4 load-balanced self-healing Pods with readiness/liveness probes, `postgres-secret`, and `postgres-pvc`) and then promoted to **Production** on **AWS EC2** (`16.171.204.44:5000`) via Jenkins SSH (`helloDocker-EC2`) or **Ansible** (`ansible/deploy.yml`). Finally, **Prometheus** (`:9090`) scrapes `/q/metrics` from all three environments simultaneously into **Grafana** (`:3000`), powering a 10-panel dashboard and automated `Product Catalog Instance Down` alerting across Dev, QA/UAT, and Production.
