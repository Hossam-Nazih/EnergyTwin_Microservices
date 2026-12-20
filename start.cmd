@echo off
rem Starts the application, SonarQube and Jenkins with Docker.   Usage: start.cmd [all ^| app ^| ci]
setlocal
cd /d "%~dp0"
set "MODE=%~1"
if "%MODE%"=="" set "MODE=all"
if /i not "%MODE%"=="all" if /i not "%MODE%"=="app" if /i not "%MODE%"=="ci" (echo Usage: start.cmd [all ^| app ^| ci] & exit /b 1)

where docker >nul 2>&1 || (echo Docker Desktop is not installed. & exit /b 1)
docker info >nul 2>&1 && goto docker_ready
echo Starting Docker Desktop...
start "" "%ProgramFiles%\Docker\Docker\Docker Desktop.exe"
set /a TRIES=0
:wait_docker
timeout /t 5 /nobreak >nul
docker info >nul 2>&1 && goto docker_ready
set /a TRIES+=1
if %TRIES% lss 60 goto wait_docker
echo Docker did not start. & exit /b 1

:docker_ready
rem one image at a time: easier on memory
set "COMPOSE_PARALLEL_LIMIT=1"
if /i "%MODE%"=="ci" goto ci

if not exist .env (
    echo Creating .env with random passwords...
    powershell -NoProfile -Command "function R { -join ((1..48) | ForEach-Object { '{0:x}' -f (Get-Random -Maximum 16) }) }; Set-Content -Encoding ascii .env @('DB_USER=energytwin', ('DB_PASSWORD=' + (R)), ('JWT_SECRET=' + (R)), ('ADMIN_BOOTSTRAP_PASSWORD=' + (R)))" || exit /b 1
)
echo Building the Java services...
where mvn >nul 2>&1
if errorlevel 1 (
    docker run --rm -v "%cd%:/w" -v energytwin-m2:/root/.m2 -w /w maven:3.9-eclipse-temurin-21 mvn -B -q -DskipTests package || exit /b 1
) else (
    call mvn -B -q -DskipTests package || exit /b 1
)
echo Starting the application...
docker compose up -d --build || exit /b 1
if /i "%MODE%"=="app" goto done

:ci
if not exist ci\.env copy ci\.env.example ci\.env >nul
findstr /r /c:"^JENKINS_ADMIN_PASSWORD=." ci\.env >nul && findstr /r /c:"^SONAR_DB_PASSWORD=." ci\.env >nul && goto ci_up
echo.
echo Choose a password for JENKINS_ADMIN_PASSWORD and SONAR_DB_PASSWORD in the file that opens, then save and close it.
start /wait notepad ci\.env
findstr /r /c:"^JENKINS_ADMIN_PASSWORD=." ci\.env >nul && findstr /r /c:"^SONAR_DB_PASSWORD=." ci\.env >nul || (echo Passwords are still empty in ci\.env & exit /b 1)
:ci_up
echo Starting SonarQube and Jenkins...
docker compose -f ci\docker-compose.yml --env-file ci\.env up -d --build || exit /b 1

:done
echo.
if /i not "%MODE%"=="ci" (
    echo Dashboard   http://localhost:3000    user admin, password: ADMIN_BOOTSTRAP_PASSWORD in .env
    echo API gateway http://localhost:8080
    echo Grafana     http://localhost:3001
)
if /i not "%MODE%"=="app" (
    echo Jenkins     http://localhost:8090    user admin, password: JENKINS_ADMIN_PASSWORD in ci\.env
    echo SonarQube   http://localhost:9000    first time: see ci\README.md to create the token
)
echo Services need a minute or two before they answer. Stop everything with stop.cmd
