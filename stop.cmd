@echo off
rem Stops the application, SonarQube and Jenkins (data is kept).
cd /d "%~dp0"
if exist .env docker compose stop
if exist ci\.env docker compose -f ci\docker-compose.yml --env-file ci\.env stop
