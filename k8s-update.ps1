$ErrorActionPreference = 'Stop'

Push-Location $PSScriptRoot
try {
    Write-Host 'Pulling latest main...'
    git pull origin main
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Write-Host 'Building hellodocker-app:1.0...'
    docker build -t hellodocker-app:1.0 .
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Write-Host 'Applying Kubernetes manifests and restarting phpapp...'
    kubectl apply -f kubernetes/
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    kubectl rollout restart deployment/phpapp
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    kubectl rollout status deployment/postgres --timeout=180s
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    kubectl rollout status deployment/phpapp --timeout=180s
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
finally {
    Pop-Location
}
