
pipeline {
    agent any // Exécute le pipeline sur n'importe quel agent Jenkins.

    options {
        skipDefaultCheckout(true) // Désactive le téléchargement automatique du dépôt.
        timestamps() // Ajoute l'heure à chaque ligne des logs.
        disableConcurrentBuilds() // Empêche deux exécutions simultanées du pipeline.
        buildDiscarder(logRotator(numToKeepStr: '15')) // Conserve uniquement les 15 dernières exécutions.
        timeout(time: 45, unit: 'MINUTES') // Arrête le pipeline après 45 minutes.
    }

    environment {
        IMAGE_NAME = 'ghcr.io/ismailboulahya/smartcampus' // Définit le nom de l'image Docker sur GHCR.
    }

    stages {
        // Récupère le code source depuis le dépôt Git.
        stage('Checkout') {
            steps {
                checkout scm // Clone le dépôt associé au projet Jenkins.
            }
        }

        // Vérifie les outils et les fichiers nécessaires à l'exécution.
        stage('Verify Environment') {
            steps {
                script {
                    sh 'java -version' // Vérifie la version de Java installée.
                    sh 'git rev-parse --short HEAD' // Affiche le hash court du commit actuel.
                    sh 'sh ./mvnw -v' // Vérifie la version de Maven via le wrapper.

                    sh 'test -f pom.xml' // Vérifie la présence du fichier de configuration Maven.
                    sh 'test -f mvnw' // Vérifie la présence du Maven Wrapper.
                    sh 'test -d frontend' // Vérifie la présence du dossier frontend.

                    // Construit la référence de l'image à partir du hash complet du commit.
                    env.IMAGE_REF = "${env.IMAGE_NAME}:" + sh(
                        script: 'git rev-parse HEAD',
                        returnStdout: true
                    ).trim()

                    // Détermine le tag selon la branche actuelle.
                    def tag = (env.BRANCH_NAME == null || env.BRANCH_NAME == 'main')
                            ? 'main' // Utilise main pour la branche principale.
                            : env.BRANCH_NAME.replaceAll('[^A-Za-z0-9._-]', '-') // Remplace les caractères non autorisés.

                    env.IMAGE_TAG = "${env.IMAGE_NAME}:${tag}" // Définit le tag de l'image selon la branche.

                    // Vérifie si Docker est installé et si son service est accessible.
                    env.DOCKER_OK = sh(
                        script: 'command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1',
                        returnStatus: true
                    ) == 0 ? 'true' : 'false'

                    // Vérifie si kubectl est installé.
                    env.KUBECTL_OK = sh(
                        script: 'command -v kubectl >/dev/null 2>&1',
                        returnStatus: true
                    ) == 0 ? 'true' : 'false'

                    // Vérifie la présence de Node.js et npm.
                    env.NODE_OK = sh(
                        script: 'command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1',
                        returnStatus: true
                    ) == 0 ? 'true' : 'false'

                    // Affiche les informations et les outils disponibles.
                    echo "Commit    : ${env.IMAGE_REF}"
                    echo "Image     : ${env.IMAGE_TAG}"
                    echo "Docker    : ${env.DOCKER_OK == 'true' ? 'disponible' : 'absent (étapes image/pub ignorées)'}"
                    echo "kubectl   : ${env.KUBECTL_OK == 'true' ? 'disponible' : 'absent (déploiement non exécuté)'}"
                    echo "Node/npm  : ${env.NODE_OK == 'true' ? 'disponible' : 'absent (frontend compilé dans le Dockerfile, pas par Maven)'}"
                }
            }
        }

        // Compile le projet et génère le fichier JAR sans exécuter les tests.
        stage('Build') {
            steps {
                sh 'sh ./mvnw -B -ntp clean package -DskipTests -Dexec.skip=true'
            }
        }

        // Exécute les tests unitaires et vérifie le fonctionnement du code.
        stage('Test') {
            steps {
                sh 'sh ./mvnw -B -ntp test -Dexec.skip=true'
            }
        }

        // Construit l'image Docker uniquement si Docker est disponible.
        stage('Build Docker image') {
            when {
                expression { env.DOCKER_OK == 'true' } // Ignore cette étape si Docker est indisponible.
            }
            steps {
                sh '''
                    DOCKER_BUILDKIT=1 docker build --pull \
                        --label org.opencontainers.image.source=https://github.com/ismailboulahya/smartcampus \
                        --label org.opencontainers.image.revision="$IMAGE_REF" \
                        --tag "$IMAGE_REF" .
                '''
                // Active BuildKit, actualise les images de base et construit l'image.
                // Ajoute les métadonnées du dépôt et du commit à l'image.
                // Attribue à l'image le tag correspondant au commit actuel.
            }
        }

        // Publie l'image Docker sur GitHub Container Registry.
        stage('Publish to GHCR') {
            when {
                allOf {
                    expression { env.DOCKER_OK == 'true' } // Vérifie que Docker est disponible.
                    expression { env.BRANCH_NAME == null || env.BRANCH_NAME == 'main' } // Autorise la publication uniquement depuis main.
                }
            }
            steps {
                // Récupère les identifiants GHCR depuis les credentials Jenkins.
                withCredentials([usernamePassword(
                    credentialsId: 'ghcr-smartcampus',
                    usernameVariable: 'GHCR_USER',
                    passwordVariable: 'GHCR_TOKEN'
                )]) {
                    sh '''
                        set +x
                        # Désactive l'affichage des commandes pour protéger les informations sensibles.

                        set -eu
                        # Arrête le script en cas d'erreur ou de variable non définie.

                        DOCKER_CONFIG="$(mktemp -d)"
                        export DOCKER_CONFIG
                        # Crée un dossier temporaire pour stocker la configuration Docker.

                        trap 'rm -rf "$DOCKER_CONFIG"' EXIT
                        # Supprime le dossier temporaire à la fin du script.

                        printf '%s' "$GHCR_TOKEN" | docker login ghcr.io --username "$GHCR_USER" --password-stdin
                        # Se connecte à GHCR sans afficher le token.

                        docker push "$IMAGE_REF"
                        # Publie l'image avec le hash du commit comme tag.

                        docker tag "$IMAGE_REF" "$IMAGE_TAG"
                        # Ajoute un deuxième tag correspondant à la branche.

                        docker push "$IMAGE_TAG"
                        # Publie également l'image avec le tag de la branche.
                    '''
                }
            }
        }
    }

    // Définit les actions à exécuter après la fin du pipeline.
    post {
        always {
            junit allowEmptyResults: true, testResults: '**/surefire-reports/*.xml'
            // Récupère et affiche les résultats des tests, même si aucun rapport n'existe.
        }

        success {
            archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
            // Archive les fichiers JAR générés et crée leur empreinte pour le suivi.
        }

        failure {
            echo 'Pipeline en échec : consulter le rapport JUnit et les logs des stages.'
            // Affiche un message indiquant où consulter les erreurs.
        }
    }
}
