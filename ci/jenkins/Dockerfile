# Jenkins with the tools this pipeline needs on top of a JDK 21 + Maven image: Node (dashboard) and Python (AI service)
ARG BASE_IMAGE=kit-jenkins:2
FROM ${BASE_IMAGE}
USER root
RUN apt-get update && apt-get install -y --no-install-recommends nodejs npm python3 python3-venv && rm -rf /var/lib/apt/lists/*
USER jenkins
# GitHub plugin: lets a GitHub webhook (push) start the build
RUN jenkins-plugin-cli --war /usr/share/jenkins/jenkins.war --plugins github
