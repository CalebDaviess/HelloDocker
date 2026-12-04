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
| Catalog | <http://localhost:8080> |
| API documentation | <http://localhost:8080/q/swagger-ui/> |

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

The direct local URL at <http://localhost:8080> does not require a login. The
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

See the [project reference](PROJECT-REFERENCE.md) for Java development, API
details, tests, Jenkins, ngrok, deployment, and troubleshooting.

## Deploy to AWS EC2 with Jenkins and Ansible (Week 9)

These two Jenkins jobs deploy an image that is **already published** to
Docker Hub (`calebdavies/hellodocker`). They do not build or test anything.
Choose the tag with the `IMAGE_TAG` build parameter, for example `build-15`.
Changing it to an older tag rolls back.

Unlike a standalone web image, the Product Catalog needs PostgreSQL. Every
EC2 server therefore runs two containers on a private Docker network:

| Container | Image | Purpose |
| --- | --- | --- |
| `product-catalog-db` | `postgres:17-alpine` | Database; data kept in the `product-catalog-data` volume |
| `product-catalog` | `calebdavies/hellodocker:<IMAGE_TAG>` | App; host port `5000` -> container `8080` |

Database settings are written to `/opt/product-catalog/db.env` (root-only,
mode `600`) on each server. The database container is created on the first
deployment only, so later deployments replace the app but keep the data.

| Role | Server | Job |
| --- | --- | --- |
| Direct SSH target | webserver2 | `Week9-Task1-EC2` (`Jenkinsfile.deploy-ec2`) |
| Ansible control node | webserver2 | `Week9-Task2-Ansible` (`Jenkinsfile.deploy-ansible`) |
| Managed nodes | webserver3, webserver4 | Deployed by `ansible/deploy.yml` |

> **EC2 public IPs change after Stop/Start.** Check AWS Console -> EC2 ->
> Instances -> Details each time. The IP is a build parameter, so you do not
> edit any file or credential when it changes. Private IPs (used in
> `ansible/inventory.ini`) normally stay the same.

### One-time setup

1. **Jenkins plugins.** `Dockerfile.jenkins` installs the SSH Agent plugin and
   the OpenSSH client. Rebuild Jenkins after pulling this change:
   `docker compose -p devops -f compose.jenkins.yaml up -d --build jenkins`
2. **EC2 instances.** Launch webserver2, webserver3 and webserver4 with
   Amazon Linux 2023 and the **same key pair**. t3.small or larger is
   recommended (Java app + PostgreSQL on each server).
3. **Security groups.**
   - webserver2: SSH TCP 22 from the public IP of the machine running Jenkins
     (your PC: search "what is my IP").
   - webserver3/4: SSH TCP 22 from webserver2 (best: its security group).
   - All three: TCP 5000 from your browser's IP.
4. **Jenkins credentials** (Manage Jenkins -> Credentials -> System -> Global
   credentials -> Add Credentials):
   - Kind **SSH Username with private key**, ID `ec2-ssh-key`, username
     `ec2-user`, Private Key -> Enter directly -> paste the whole `.pem` file
     including the BEGIN/END lines. Never commit the `.pem` file.
   - Kind **Secret text**, ID `catalog-db-password`: a password for the EC2
     PostgreSQL databases. It is only applied when a server's database is
     first created; if you change it later, remove the
     `product-catalog-data` volume on that server (this deletes its data).

### Task 1: Jenkins deploys directly to webserver2

1. Jenkins -> New Item -> `Week9-Task1-EC2` -> Pipeline.
2. Definition **Pipeline script from SCM**, SCM **Git**, repository
   `https://github.com/CalebDaviess/HelloDocker.git`, branch `*/main`,
   Script Path `Jenkinsfile.deploy-ec2`. Enable Lightweight checkout. Save.
3. Click **Build Now** once (it fails at "Check parameters" while Jenkins
   learns the parameters). Then use **Build with Parameters**:
   `EC2_HOST` = webserver2's current public IPv4, `IMAGE_TAG` = `build-15`.
4. In Console Output look for "Pulling Docker image", "Starting new
   application container", "Catalog API is responding" and "Deployment to
   AWS EC2 completed successfully!".
5. Open `http://<webserver2 public IP>:5000`.

### Task 2: Jenkins + Ansible deploy to webserver3 and webserver4

1. Edit `ansible/inventory.ini`: replace the placeholders with the
   **private** IPv4 addresses of webserver3 and webserver4. Commit and push.
2. Jenkins -> New Item -> `Week9-Task2-Ansible` -> Pipeline, same SCM
   settings, Script Path `Jenkinsfile.deploy-ansible`. Save.
3. **Build Now** once, then **Build with Parameters**: `CONTROL_HOST` =
   webserver2's current public IPv4, `IMAGE_TAG` = `build-15`.
4. The pipeline:
   1. Installs Ansible in `~/ansible-venv` on webserver2.
   2. Copies `inventory.ini` and `deploy.yml` to `~/ansible`.
   3. Runs this command on webserver2, with Jenkins' SSH agent forwarded
      (`ssh -A`) so the private key never leaves Jenkins:
      `ansible-playbook -i inventory.ini deploy.yml -e @<temp vars file>`
5. Open `http://<webserver3 public IP>:5000` and
   `http://<webserver4 public IP>:5000`.

`ansible-playbook` runs Ansible, `-i inventory.ini` chooses **which**
servers, `deploy.yml` lists **what** to do, and `-e` passes the image tag
and database password.

### Common errors

| Message | Meaning / fix |
| --- | --- |
| `Set EC2_HOST ...` / `Set CONTROL_HOST ...` | Use **Build with Parameters** and enter the current public IP. |
| `Connection timed out` on port 22 | Wrong or stale public IP, instance stopped, or the security group does not allow your Jenkins machine's IP. |
| `Permission denied (publickey)` | Credential `ec2-ssh-key` is not the key pair the instance was launched with, or username is not `ec2-user`. |
| `No such DSL method 'sshagent'` | SSH Agent plugin missing; rebuild Jenkins (setup step 1). |
| `Could not find credentials entry with ID` | Create `ec2-ssh-key` / `catalog-db-password` with exactly these IDs. |
| `inventory.ini still has placeholder IPs` | Put webserver3/4 private IPs in `ansible/inventory.ini` and push. |
| Ansible `UNREACHABLE!` | webserver3/4 security group must allow SSH from webserver2; check the private IPs; all servers need the same key pair. |
| `test -n "$SSH_AUTH_SOCK"` fails | Agent forwarding did not happen; the deploy stage must use `ssh -A` inside `sshagent`. |
| `Catalog API did not respond` / `uri` task fails | Check `sudo docker logs product-catalog` on the server; often a database password mismatch (see `catalog-db-password` note). |
| Browser cannot open `:5000` | Allow TCP 5000 from your IP in the security group. |
