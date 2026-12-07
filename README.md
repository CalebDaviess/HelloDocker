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

| Document | Contents |
| --- | --- |
| [PLAN.md](PLAN.md) | User stories, acceptance criteria, and week-by-week DevOps delivery timeline |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Overview of all hosting layers, what each layer can access, and how this compares to real-world AWS practice |
| [PROJECT-REFERENCE.md](PROJECT-REFERENCE.md) | Java development, API details, tests, local Jenkins, SonarQube, ngrok, and local Compose deployment |
| [DEPLOY-NOTES.md](DEPLOY-NOTES.md) | How localhost, ngrok, Jenkins CI, and AWS EC2 fit together, the Week 9 Jenkins + Ansible AWS deployment guide, and [local Kubernetes setup](DEPLOY-NOTES.md#local-kubernetes-setup-docker-desktop-kind) |
