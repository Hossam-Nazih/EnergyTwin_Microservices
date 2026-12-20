# Jenkins and SonarQube

Jenkins (http://localhost:8090) builds and tests the Java services, builds the React dashboard, tests the Python AI
service with the real models and checks the Compose file, then SonarQube (http://localhost:9000) analyses them
and the build fails if the quality gate fails. Commands run from the repository root. SonarQube alone used 3 GB of RAM in our test, so stop the application stack and other containers first.

1. Copy `ci/.env.example` to `ci/.env`; choose `JENKINS_ADMIN_PASSWORD` and `SONAR_DB_PASSWORD`.
2. `docker compose -f ci/docker-compose.yml --env-file ci/.env up -d sonarqube`
3. Open http://localhost:9000 (first login `admin` / `admin`), set a new password, generate a **User Token**
   and put it in `SONAR_TOKEN` in `ci/.env`.
4. `docker compose -f ci/docker-compose.yml --env-file ci/.env up -d`
5. Open http://localhost:8090 (user `admin`). The `energytwin` job starts its first build by itself; later use **Build Now**.
   After editing the `Jenkinsfile`, restart Jenkins.

Stop with `docker compose -f ci/docker-compose.yml --env-file ci/.env stop`.

Notes
* The Jenkins image is built from `ci/jenkins/Dockerfile` on top of `kit-jenkins:2`, a local image. On another machine set
  `JENKINS_BASE_IMAGE` to an image with JDK 21, Maven, the docker CLI and the Jenkins pipeline, git and junit plugins
  (it must also create its own admin account).
* Jenkins reads the sources mounted from this folder, so nothing has to be pushed to GitHub first.
* Analysed: the Java modules. The React and Python parts are built and tested, not analysed.
* The pipeline does not build Docker images (that would require giving Jenkins control of the Docker engine).
