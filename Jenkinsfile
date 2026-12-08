pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
    }

    environment {
        IMAGE_NAME     = 'ghcr.io/ismailboulahya/smartcampus'
        KUBE_NAMESPACE = 'default'
    }

    parameters {
        booleanParam(name: 'DEPLOY', defaultValue: true,
                description: 'Déployer sur le cluster de test (branche main uniquement)')
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Verify Environment') {
            steps {
                // Échoue ici, avec un message lisible, plutôt qu'au milieu du build.
                sh 'java -version'
                sh 'mvn -version'
                sh 'node -v'
                sh 'npm -v'
                sh 'git rev-parse --short HEAD'
                sh 'docker version'
                sh 'command -v kubectl >/dev/null'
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
                // -Dexec.skip=true : on réutilise le frontend/dist produit par le
                // stage Build au lieu de relancer npm ci + vite (2e build inutile).
                sh 'mvn -B test -Dexec.skip=true'
            }
        }

        stage('Build Docker image') {
            steps {
                script {
                    def commit = sh(script: 'git rev-parse HEAD', returnStdout: true).trim()
                    env.IMAGE_REF = "${env.IMAGE_NAME}:${commit}"
                    env.IMAGE_TAG = "${env.IMAGE_NAME}:main"
                }
                sh '''
                    DOCKER_BUILDKIT=1 docker build --pull \
                        --label org.opencontainers.image.source=https://github.com/ismailboulahya/smartcampus \
                        --label org.opencontainers.image.revision="$IMAGE_REF" \
                        --tag "$IMAGE_REF" .
                '''
            }
        }

        stage('Publish to GHCR') {
            when {
                expression { env.BRANCH_NAME == null || env.BRANCH_NAME == 'main' }
            }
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
                        docker tag "$IMAGE_REF" "$IMAGE_TAG"
                        docker push "$IMAGE_TAG"
                    '''
                }
            }
        }
    }

    post {
        always {
            junit allowEmptyResults: true, testResults: '**/surefire-reports/*.xml'
        }
        success {
            archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
        }
        failure {
            echo 'Pipeline en échec : consulter le rapport JUnit et les logs des stages.'
        }
    }
}
