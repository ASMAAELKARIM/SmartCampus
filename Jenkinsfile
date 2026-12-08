pipeline {
    // Pas de bloc `tools {}` : il rend le pipeline impossible à parser quand le
    // contrôleur Jenkins n'a pas exactement ces outils déclarés (vérifié : un
    // Jenkins standard rejette "Maven-3.9" et le type "nodejs" si le plugin
    // NodeJS n'est pas installé). Maven et Node sont donc pris dans le PATH de
    // l'agent et contrôlés explicitement par le stage "Verify Environment".
    // Si vous préférez les outils gérés par Jenkins, configurez-les dans
    // Manage Jenkins > Tools puis remettez un bloc tools { maven '...'; nodejs '...' }.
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
        // Un job non multibranche n'expose pas BRANCH_NAME : la valeur par défaut
        // reste donc "true" pour ce cas (voir la condition du stage Deploy).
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
                sh 'command -v kubectl >/dev/null || echo "kubectl absent : le stage Deploy échouera"'
                sh 'ls -ld frontend'
            }
        }

        stage('Build') {
            steps {
                // npm ci + vite build sont lancés par exec-maven-plugin (phase
                // generate-resources) : c'est le seul build du frontend du pipeline.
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

        stage('Deploy to test') {
            when {
                expression { params.DEPLOY && (env.BRANCH_NAME == null || env.BRANCH_NAME == 'main') }
            }
            steps {
                withCredentials([file(credentialsId: 'kubeconfig-smartcampus', variable: 'KUBECONFIG')]) {
                    script {
                        try {
                            sh '''
                                set -eu
                                kubectl -n "$KUBE_NAMESPACE" set image \
                                    deployment/smartcampus smartcampus="$IMAGE_REF"
                                # Le rollout ne se termine que lorsque les readinessProbe
                                # (/api/health/ready) passent : l'app et la base sont validées.
                                kubectl -n "$KUBE_NAMESPACE" rollout status \
                                    deployment/smartcampus --timeout=600s
                                kubectl -n "$KUBE_NAMESPACE" get pods \
                                    -l app=smartcampus -o wide
                            '''
                        } catch (erreur) {
                            echo 'Déploiement en échec : retour à la révision précédente.'
                            sh '''
                                set +e
                                kubectl -n "$KUBE_NAMESPACE" rollout undo deployment/smartcampus
                                kubectl -n "$KUBE_NAMESPACE" rollout status \
                                    deployment/smartcampus --timeout=600s
                            '''
                            throw erreur
                        }
                    }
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
