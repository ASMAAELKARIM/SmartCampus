pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '15'))
        timeout(time: 45, unit: 'MINUTES')
    }

    environment {
        IMAGE_NAME = 'ghcr.io/ismailboulahya/smartcampus'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Verify Environment') {
            steps {
                script {
                    // Seuls java et git sont garantis sur l'agent.
                    // Maven n'est pas installé : mvnw (distributionType=only-script)
                    // le télécharge tout seul dans ~/.m2/wrapper au premier build.
                    sh 'java -version'
                    sh 'git rev-parse --short HEAD'
                    sh 'sh ./mvnw -v'

                    sh 'test -f pom.xml'
                    sh 'test -f mvnw'
                    sh 'test -d frontend'

                    env.IMAGE_REF = "${env.IMAGE_NAME}:" + sh(script: 'git rev-parse HEAD', returnStdout: true).trim()
                    // Ce job est un pipeline simple (pas multibranche) : BRANCH_NAME
                    // vaut null quand on est sur main. On normalise donc le tag.
                    def tag = (env.BRANCH_NAME == null || env.BRANCH_NAME == 'main')
                            ? 'main'
                            : env.BRANCH_NAME.replaceAll('[^A-Za-z0-9._-]', '-')
                    env.IMAGE_TAG = "${env.IMAGE_NAME}:${tag}"

                    // Capacités optionnelles : leur absence n'échoue plus le build.
                    env.DOCKER_OK = sh(script: 'command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1',
                                       returnStatus: true) == 0 ? 'true' : 'false'
                    env.KUBECTL_OK = sh(script: 'command -v kubectl >/dev/null 2>&1',
                                        returnStatus: true) == 0 ? 'true' : 'false'
                    env.NODE_OK = sh(script: 'command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1',
                                     returnStatus: true) == 0 ? 'true' : 'false'

                    echo "Commit    : ${env.IMAGE_REF}"
                    echo "Image     : ${env.IMAGE_TAG}"
                    echo "Docker    : ${env.DOCKER_OK == 'true' ? 'disponible' : 'absent (étapes image/pub ignorées)'}"
                    echo "kubectl   : ${env.KUBECTL_OK == 'true' ? 'disponible' : 'absent (déploiement non exécuté)'}"
                    echo "Node/npm  : ${env.NODE_OK == 'true' ? 'disponible' : 'absent (frontend compilé dans le Dockerfile, pas par Maven)'}"
                }
            }
        }

        stage('Build') {
            steps {
                // -Dexec.skip=true : le frontend n'est PAS compilé ici (pas de npm sur
                // l'agent). Il l'est dans le stage node du Dockerfile, qui copie
                // frontend/dist dans le jar final de l'image.
                sh 'sh ./mvnw -B -ntp clean package -DskipTests -Dexec.skip=true'
            }
        }

        stage('Test') {
            steps {
                // Les tests utilisent H2 en mémoire (src/test/resources/application-test.properties) :
                // aucun conteneur PostgreSQL n'est requis.
                sh 'sh ./mvnw -B -ntp test -Dexec.skip=true'
            }
        }

        stage('Build Docker image') {
            when {
                expression { env.DOCKER_OK == 'true' }
            }
            steps {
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
                allOf {
                    expression { env.DOCKER_OK == 'true' }
                    expression { env.BRANCH_NAME == null || env.BRANCH_NAME == 'main' }
                }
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
