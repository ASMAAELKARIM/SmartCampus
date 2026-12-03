pipeline {
    agent any

    tools {
        maven 'Maven-3.9'
        nodejs 'NodeJS-26'
    }

    options {
        skipDefaultCheckout(true)
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Verify Environment') {
            steps {
                sh 'java -version'
                sh 'mvn -version'
                sh 'node -v'
                sh 'npm -v'
                sh 'ls -ld frontend'
            }
        }

        stage('Build') {
            steps {
                sh 'mvn -B clean package -DskipTests'
            }
        }

        stage('Test') {
            steps {
                sh 'mvn -B test'
            }
        }

        stage('Build Docker image') {
            steps {
                script {
                    def commit = sh(script: 'git rev-parse HEAD', returnStdout: true).trim()
                    env.IMAGE_REF = "ghcr.io/ismailboulahya/smartcampus:${commit}"
                }
                sh '''
                    docker build --label org.opencontainers.image.source=https://github.com/ismailboulahya/smartcampus \
                        --tag "$IMAGE_REF" .
                '''
            }
        }

        stage('Publish to GHCR') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'ghcr-smartcampus',
                        usernameVariable: 'GHCR_USER', passwordVariable: 'GHCR_TOKEN')]) {
                    sh '''
                        set +x
                        set -eu
                        DOCKER_CONFIG="$(mktemp -d)"
                        export DOCKER_CONFIG
                        trap 'rm -rf "$DOCKER_CONFIG"' EXIT
                        printf '%s' "$GHCR_TOKEN" | docker login ghcr.io --username "$GHCR_USER" --password-stdin
                        docker push "$IMAGE_REF"
                    '''
                }
            }
        }
    }
}
