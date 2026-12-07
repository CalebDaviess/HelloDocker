# Architecture & Hosting Layers

This repository grew across multiple DevOps workshop stages. Each layer runs the same **Product Catalog** Quarkus + PostgreSQL application, but for a different purpose and with different access.

---

## 1. Layers & What Each One Has Access To

| Layer | Where it runs | URL / Port | What it has access to | Purpose |
| --- | --- | --- | --- | --- |
| **Local Docker Compose** (`compose.yaml`, `infra.yaml`) | Local Docker Desktop | `http://localhost:8083` (or `8081` with `start-dev-stack.ps1`) | App container (`web`), PostgreSQL (`postgres` + `product-catalog-data` volume), optional Nginx gateway (`public-gateway`) | Fast local development and testing |
| **Nginx + ngrok** (`nginx.public.conf`, `start-dev-stack.ps1`) | Local Docker + ngrok tunnel | `https://matcher-actress-undivided.ngrok-free.dev` (`8082`) | **Only** the Basic-Auth-protected Catalog UI/API (`web:8080`) and `/github-webhook/` (`jenkins:8080`) — **no** direct DB, Docker, or Jenkins UI access | Safely expose the demo UI and GitHub webhook to the internet |
| **Jenkins + SonarQube CI** (`compose.jenkins.yaml`, `Jenkinsfile`) | Local Docker (`devops` project) | Jenkins: `http://localhost:8084` / SonarQube: `http://localhost:9000` | Local Docker socket (`/var/run/docker.sock`), Maven build agent, SonarQube code/coverage scanner, Docker Hub credentials, and EC2 SSH key (`ec2-ssh-key`) | Automated build, tests, code quality gate, Docker Hub publish, and EC2 deploy |
| **Local Kubernetes** (`kubernetes/`, `.vscode/tasks.json`) | Docker Desktop `kind` (3 nodes) | `http://localhost:8080` (VS Code auto port-forward) or NodePort | 4 load-balanced `phpapp` Pods, `phpapp-service`, and persistent `postgres` (`postgres-pvc` 1Gi) | Container orchestration, self-healing, rolling updates, and load balancing |
| **AWS EC2 (+ Ansible)** (`Jenkinsfile.deploy-ec2`, `Jenkinsfile.deploy-ansible`, `ansible/`) | AWS `eu-north-1` (`webserver2` Elastic IP `16.171.204.44`) | `http://16.171.204.44:5000` | `product-catalog` container + `product-catalog-db` (`product-catalog-data` volume) on private Docker network; `webserver2` can also SSH via Ansible to `webserver3`/`webserver4` | Cloud VM hosting & automated remote deployment |
| **Prometheus + Grafana** (`compose.monitoring.yaml`, `monitoring/`) | Local Docker | Grafana: `http://localhost:3000` (`admin` / `Blackbird2020`) / Prometheus: `http://localhost:9090` | Read-only `/q/metrics` HTTP scrape access to Compose (`8081`/`8083`) and Kubernetes (`8080`) | Metrics collection, JVM/HTTP/CPU graphs, and dashboards across environments |

---

## 2. Why Are There So Many Ways of Hosting This App?

In a real production team, you would **not** run all of these hosting setups permanently for one application. Here, they exist because the project mirrors a progressive DevOps workflow:

1. **Docker Compose** — run the app + PostgreSQL locally in one command.
2. **Nginx + ngrok** — add a reverse proxy with authentication and let GitHub reach your local Jenkins webhook.
3. **Jenkins + SonarQube** — automate testing, quality gates, and publishing images to Docker Hub.
4. **AWS EC2 + Ansible** — deploy the published image to real cloud servers.
5. **Kubernetes** — replace manual server management with declarative replicas, self-healing, and service load balancing.
6. **Prometheus + Grafana** — observe how the app behaves across environments.

### Is This Normal Practice with AWS?

In real-world AWS teams:
- **Local development** almost always uses **Docker Compose** (or local Kubernetes) so developers can work fast without touching the cloud.
- **CI/CD** (GitHub Actions, Jenkins, etc.) builds, tests, and pushes images to a registry (ECR or Docker Hub).
- **Production on AWS** usually picks **one** runtime layer:
  - **EC2** (simple single-VM or Ansible-managed VMs),
  - **ECS / Fargate** (managed Docker containers without managing Kubernetes), or
  - **EKS** (managed Kubernetes for multi-service / high-scale orchestration).
- **Observability** (Prometheus + Grafana, or AWS CloudWatch) sits alongside whichever runtime you chose to monitor them uniformly.
