# Dev & Deployment Notes

How local development, ngrok, Jenkins CI, and AWS EC2 deployments fit together for the Product Catalog.

---

## How everything fits together

| Environment | How it starts | Auto-updates on `git push main`? | URL |
| --- | --- | --- | --- |
| **Local dev + ngrok** | `.\start-dev-stack.ps1` + manual `ngrok` window | No (local Docker build) | `http://localhost:8081` (direct), `http://localhost:8082` (gateway), ngrok URL |
| **Jenkins CI (`HelloDocker`)** | Runs locally on Docker (`http://localhost:8084`) | **Yes** — GitHub webhook via ngrok triggers build, tests, SonarQube, and Docker Hub push (`build-N`) | `http://localhost:8084` |
| **AWS EC2 deploy jobs** | Manual **Build with Parameters** in Jenkins | **No (by design)** — you choose the `IMAGE_TAG` to deploy or roll back | `http://<EC2 public IP>:5000` |

### Key things to know
- **Localhost and ngrok work normally regardless of AWS.** Stopping or running EC2 instances has zero effect on your local stack (`localhost:8084`, `8081`, `8082`, `8083`, or ngrok).
- **Start EC2 first if you stopped it.** If you stop your EC2 instances to save AWS credits, start them in AWS Console before running a Jenkins deploy job.
- **EC2 public IPs change after Stop/Start.** Always check AWS Console → EC2 → Instances → Details for `webserver2`'s current **Public IPv4** and pass it into **Build with Parameters**. Private IPs (used in `ansible/inventory.ini`) normally stay the same.
- **Why AWS does not auto-update on push:** Pushing to `main` builds and publishes a new image tag (e.g. `build-16`) to Docker Hub via `HelloDocker`, but does not touch AWS automatically. That way pushes never fail when EC2 instances are stopped, and you control upgrades and rollbacks explicitly.

---

## Day-to-day workflow

1. **Develop locally:** run `.\start-dev-stack.ps1` (starts Jenkins, SonarQube, Postgres, app, and gateway). Optionally start ngrok in a separate PowerShell window if you want GitHub webhooks or public access.
2. **Build & publish a new image:** push to `main`. Jenkins (`HelloDocker`) runs tests, SonarQube, and pushes `calebdavies03/hellodocker:build-<N>` to Docker Hub.
3. **Deploy to AWS EC2 (when ready):**
   - Make sure your EC2 instances are **Running** in AWS Console.
   - Check `webserver2`'s current Public IPv4.
   - Run `helloDocker-EC2` (single server) or `helloDocker-Ansible` (two managed servers) via **Build with Parameters** with the desired `IMAGE_TAG`.
4. **When finished:** stop the EC2 instances in AWS Console so they don't use up credits.

---

## AWS EC2 Deployment with Jenkins & Ansible (Week 9)

These two Jenkins jobs deploy an image that is **already published** to Docker Hub (`calebdavies03/hellodocker`). They do not rebuild or test the app. Set `IMAGE_TAG` (for example `build-5`) to deploy or roll back.

Because the Product Catalog requires PostgreSQL, each EC2 server runs two containers on a private Docker network (`product-catalog-net`):

| Container | Image | Purpose |
| --- | --- | --- |
| `product-catalog-db` | `postgres:17-alpine` | Database; data persisted in the `product-catalog-data` Docker volume |
| `product-catalog` | `calebdavies03/hellodocker:<IMAGE_TAG>` | App; host port `5000` → container port `8080` |

Database settings are written to `/opt/product-catalog/db.env` (root-only, mode `600`). The database container is created only on the first deployment, so later deployments replace the app container while keeping existing data.

| Role | Server | Jenkins Job / Script |
| --- | --- | --- |
| Direct SSH target | `webserver2` | `helloDocker-EC2` (`Jenkinsfile.deploy-ec2`) |
| Ansible control node | `webserver2` | `helloDocker-Ansible` (`Jenkinsfile.deploy-ansible`) |
| Managed nodes | `webserver3`, `webserver4` | Deployed by `ansible/deploy.yml` |

### One-time setup

1. **Jenkins plugins:** `Dockerfile.jenkins` installs the SSH Agent plugin and OpenSSH client. Rebuild Jenkins after pulling:
   ```powershell
   docker compose -p devops -f compose.jenkins.yaml up -d --build jenkins
   ```
2. **EC2 instances:** Launch `webserver2`, `webserver3`, and `webserver4` with Amazon Linux 2023 (`t3.micro` or `t3.small`) using the **same key pair** (e.g. `webserver.pem`).
3. **Security group inbound rules** (shared across all 3 instances):
   - **SSH (TCP 22)** from your PC's public IP (`/32`) — allows local Jenkins to reach `webserver2`.
   - **SSH (TCP 22)** from the security group itself — allows `webserver2` (Ansible) to reach `webserver3` and `webserver4` over private IPs.
   - **Custom TCP (port 5000)** from your browser's IP — allows opening the app.
4. **Jenkins credentials** (*Manage Jenkins → Credentials → System → Global credentials → Add Credentials*):
   - **`ec2-ssh-key`** (*SSH Username with private key*): username `ec2-user`, Private Key → Enter directly → paste the full `.pem` file (including `BEGIN`/`END` lines). Never commit `.pem` files.
   - **`catalog-db-password`** (*Secret text*): PostgreSQL password for the EC2 databases. Applied when a server's database volume is first created; changing it later requires removing the `product-catalog-data` volume on that server (which deletes its data).

### Task 1: Jenkins deploys directly to `webserver2`

1. Jenkins → **New Item** → `helloDocker-EC2` → **Pipeline**.
2. **Pipeline script from SCM** → Git → `https://github.com/CalebDaviess/HelloDocker.git`, branch `*/main`, Script Path `Jenkinsfile.deploy-ec2`, enable **Lightweight checkout**, **Save**.
3. Click **Build Now** once (fails at *Check parameters* while Jenkins registers the parameters), then refresh.
4. Click **Build with Parameters**:
   - `EC2_HOST` = `webserver2`'s current Public IPv4 (IP only, no extra text)
   - `IMAGE_TAG` = e.g. `build-5`
5. Verify in Console Output (*Pulling Docker image*, *Starting new application container*, *Catalog API is responding*) and open `http://<webserver2 public IP>:5000`.

### Task 2: Jenkins + Ansible deploy to `webserver3` and `webserver4`

1. Put `webserver3` and `webserver4`'s **private** IPv4 addresses in `ansible/inventory.ini`, commit, and push.
2. Jenkins → **New Item** → `helloDocker-Ansible` → **Copy from** `helloDocker-EC2` → change **Script Path** to `Jenkinsfile.deploy-ansible` → **Save**.
3. Click **Build Now** once, refresh, then **Build with Parameters**:
   - `CONTROL_HOST` = `webserver2`'s current Public IPv4
   - `IMAGE_TAG` = e.g. `build-5`
4. Jenkins installs Ansible into `~/ansible-venv` on `webserver2`, copies `inventory.ini` and `deploy.yml` to `~/ansible`, and runs `ansible-playbook -i inventory.ini deploy.yml` with SSH agent forwarding (`ssh -A`) so the private key never leaves Jenkins.
5. Open `http://<webserver3 public IP>:5000` and `http://<webserver4 public IP>:5000`.

### Common errors

| Message | Meaning / fix |
| --- | --- |
| `Set EC2_HOST ...` / `Set CONTROL_HOST ...` | Use **Build with Parameters** and enter the current public IP. |
| `hostname contains invalid characters` | Enter only the IP address (e.g. `13.51.172.242`), with no label or spaces. |
| `Connection timed out` on port 22 | Wrong/stale public IP, instance stopped, or security group doesn't allow your PC's current public IP. |
| `Permission denied (publickey)` | Credential `ec2-ssh-key` doesn't match the instance's key pair, or username isn't `ec2-user`. |
| `No such DSL method 'sshagent'` | SSH Agent plugin missing; rebuild Jenkins (see One-time setup step 1). |
| `Could not find credentials entry with ID` | Create `ec2-ssh-key` and `catalog-db-password` with those exact IDs. |
| `inventory.ini still has placeholder IPs` | Put `webserver3`/`4` private IPs in `ansible/inventory.ini` and push. |
| Ansible `UNREACHABLE!` | Security group must allow SSH from itself; verify private IPs and that all 3 servers share one key pair. |
| `test -n "$SSH_AUTH_SOCK"` fails | Agent forwarding didn't happen; deploy stage must use `ssh -A` inside `sshagent`. |
| `Catalog API did not respond` / `uri` task fails | Run `sudo docker logs product-catalog` on the server; often a DB password mismatch. |
| Browser cannot open `:5000` | Allow Custom TCP port `5000` from your IP in the security group. |


---

## Local Kubernetes Setup (Docker Desktop kind)

Use this guide to run the Product Catalog on a local multi-node Kubernetes cluster with Docker Desktop.

### 1. Prerequisites & Cluster Creation

1. Install **Docker Desktop** and start it.
2. Open **Docker Desktop → Settings → Kubernetes**:
   - Check **Enable Kubernetes**.
   - Select **kind** as the cluster mode with **3 nodes** (`desktop-control-plane`, `desktop-worker`, `desktop-worker2`) — tested on Kubernetes `v1.37.0`.
   - Click **Apply & restart**.
3. Verify the cluster and system Pods in PowerShell:

   ```powershell
   kubectl config current-context   # should print: docker-desktop
   kubectl get nodes -o wide        # all 3 nodes should be Ready
   kubectl get pods -n kube-system  # all system Pods should be 1/1 Running
   ```

> **Note:** On fresh cluster startup, `kube-proxy` Pods can occasionally enter `Error` / `CrashLoopBackOff` due to a dual-stack NodeIP update. Restart them if needed:
>
> ```powershell
> kubectl delete pod -n kube-system -l k8s-app=kube-proxy
> ```

### 2. Image & Manifests

`kubernetes/deployment.yaml` pulls the CI-published Docker Hub image (`calebdavies03/hellodocker:build-5`) — the same image built, tested, and SonarQube-verified by Jenkins and deployed to AWS EC2 — and overrides `QUARKUS_HTTP_PORT=80` for the Kubernetes `Service`. Database credentials are stored in a Kubernetes `Secret` (`postgres-secret`) referenced via `secretKeyRef`, with container CPU/memory requests and limits configured.

### 3. Deploy to Kubernetes

Apply all manifests in `kubernetes/` (`postgres` Deployment + Service, `phpapp` 4-replica Deployment, and `phpapp-service` NodePort Service):

```powershell
kubectl apply -f kubernetes/
kubectl rollout status deployment/postgres --timeout=180s
kubectl rollout status deployment/phpapp --timeout=180s
```

Verify the running Pods, Service, and Endpoints:

```powershell
kubectl get pods -o wide
kubectl get services
kubectl get endpointslices -l kubernetes.io/service-name=phpapp-service
```

### 4. Access the App

- **VS Code (automatic):** Opening this folder in VS Code automatically runs the background task `"Kubernetes: Port-Forward App (8080:80)"` (configured in `.vscode/tasks.json`), forwarding `http://localhost:8080` to `service/phpapp-service:80`.
- **Manual:**
  ```powershell
  kubectl port-forward service/phpapp-service 8080:80
  ```
  *(Docker Compose's `compose.yaml` defaults to host port `8083`, so both can run at the same time without conflicting on `8080`.)*

### 5. Self-Healing, Load Balancing & Scaling

- **Self-healing:** Delete any `phpapp` Pod and watch the ReplicaSet replace it automatically:
  ```powershell
  kubectl delete pod <pod-name>
  kubectl get pods -l app=phpapp -o wide
  ```
- **Load balancing:** Send 20 requests from a temporary BusyBox Pod and check which Pods served them:
  ```powershell
  kubectl run lb-test --rm --attach --restart=Never --image=busybox:1.36 -- sh -c 'i=1; while [ $i -le 20 ]; do wget -T 5 -qO- "http://phpapp-service/?workshop10=$i" >/dev/null; i=$((i+1)); done; echo DONE'
  kubectl logs -l app=phpapp --prefix=true --since=5m --tail=50 | Select-String "workshop10"
  ```
- **Scaling:** Change `replicas: 4` to `replicas: 6` in `kubernetes/deployment.yaml` and re-apply:
  ```powershell
  kubectl apply -f kubernetes/
  kubectl rollout status deployment/phpapp --timeout=180s
  ```

- **Update from `main` in one command:** Run `.\k8s-update.ps1` to pull `origin/main`, apply `kubernetes/`, and wait for `postgres` and `phpapp` to roll out.

---

## Monitoring (Local Prometheus & Grafana)

The Quarkus app exposes Prometheus metrics at `/q/metrics` (via `quarkus-micrometer-registry-prometheus`).

### New-developer setup

1. Start the app (either **Docker Compose** `docker compose up -d --build`, or **Kubernetes** with `kubectl port-forward service/phpapp-service 8080:80`).
2. Start Prometheus and Grafana (no Grafana Cloud account required):
   ```powershell
   docker compose -f compose.monitoring.yaml up -d
   ```
3. Open **Grafana** at <http://localhost:3000> and sign in:
   - **Username:** `admin`
   - **Password:** `Blackbird2020`
4. Open **Dashboards → `Product Catalog Overview`** in the left sidebar (Prometheus is already pre-configured as the default datasource).
5. **Prometheus** (<http://localhost:9090>) automatically scrapes:
   - **Docker Compose:** `host.docker.internal:8081/q/metrics`
   - **Kubernetes:** `host.docker.internal:8080/q/metrics` (active whenever `kubectl port-forward service/phpapp-service 8080:80` is running)
   - **AWS EC2:** `16.171.204.44:5000/q/metrics`
