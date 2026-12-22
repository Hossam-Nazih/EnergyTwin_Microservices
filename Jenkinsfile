// CI for EnergyTwin: Java services, React dashboard, Python AI service, compose file, SonarQube quality gate.
// The local setup (ci/jenkins/job.groovy) makes an SCM job on the GitHub repository; /src is only a fallback.
pipeline {
    agent any
    options {
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '10'))
        timeout(time: 40, unit: 'MINUTES')
    }
    environment {
        MAVEN_OPTS = '-Xmx512m'
    }
    stages {
        stage('Sources') {
            steps {
                script {
                    try {
                        // normal case: the job reads the GitHub repository, so builds show their commits
                        checkout scm
                    } catch (err) {
                        // job defined inline: use the project folder mounted at /src
                        if (!fileExists('/src/pom.xml')) { throw err }
                        deleteDir()
                        sh 'cd /src && tar --exclude=./.git --exclude=target --exclude=node_modules --exclude=.env -cf - . | tar -C "$WORKSPACE" -xf -'
                    }
                }
            }
        }
        stage('Build and test') {
            steps {
                // the CI container's connection to Maven Central drops now and then: retry downloads, then the whole step
                retry(4) {
                    sh 'mvn -B -ntp -Dmaven.wagon.http.retryHandler.count=5 -Dmaven.wagon.http.pool=false -Dmaven.wagon.httpconnection.readTimeout=120000 clean verify'
                }
            }
            post {
                always {
                    junit testResults: '**/target/surefire-reports/*.xml', allowEmptyResults: true
                }
            }
        }
        stage('Dashboard (React)') {
            steps {
                dir('frontend') {
                    sh 'npm ci --no-audit --no-fund && npm run build'
                }
            }
        }
        stage('AI service (Python)') {
            steps {
                // the virtual environment is kept in JENKINS_HOME so TensorFlow is downloaded only once
                sh '''
                    VENV="$JENKINS_HOME/venv-ai"
                    [ -x "$VENV/bin/python" ] || python3 -m venv "$VENV"
                    "$VENV/bin/pip" install -q -r inference_service/requirements.txt pytest==8.3.4 httpx==0.28.1
                    cd inference_service && "$VENV/bin/python" -m pytest -q --junitxml=test-report.xml
                '''
            }
            post {
                always {
                    junit testResults: 'inference_service/test-report.xml', allowEmptyResults: true
                }
            }
        }
        stage('Docker Compose file') {
            steps {
                // syntax and variable check only; dummy values, the pipeline has no access to the Docker engine
                sh 'DB_PASSWORD=ci JWT_SECRET=ci docker compose -f docker-compose.yml config -q'
            }
        }
        stage('SonarQube analysis and quality gate') {
            when {
                expression { env.SONAR_TOKEN?.trim() }
            }
            steps {
                // SONAR_HOST_URL and SONAR_TOKEN come from the environment; the token is never printed
                sh 'mvn -B -ntp sonar:sonar -Dsonar.projectKey=energytwin -Dsonar.projectName=EnergyTwin -Dsonar.qualitygate.wait=true'
            }
        }
    }
    post {
        success {
            archiveArtifacts artifacts: '*/target/*.jar', fingerprint: true
        }
    }
}
