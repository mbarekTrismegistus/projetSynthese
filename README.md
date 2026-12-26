# E-Bank Suite

E-Bank Suite étend une application bancaire en microservices avec la gestion des demandes de crédit. Un client dépose sa demande depuis Angular ou Telegram. Les deux canaux utilisent le même service métier : le conseiller retrouve toutes les demandes, prend une décision motivée, puis le client consulte son statut et reçoit une notification. Le suivi depuis Telegram complète ce parcours.

Ce README présente l'architecture, le fonctionnement, la configuration, le lancement et les scénarios de vérification du projet. Les captures proviennent d'une démonstration exécutée avec les comptes fictifs.

## Composition du dépôt

| Élément | Rôle | Emplacement |
| --- | --- | --- |
| Angular | Espace client, dépôt, historique, notifications et tableau de bord conseiller | [`frontend/`](frontend/) |
| Gateway et Eureka | Point d'entrée REST et découverte des services | [`backend/gateway/`](backend/gateway/), [`backend/discovery-service/`](backend/discovery-service/) |
| Customer Service et EBank Service | Services bancaires existants, accessibles en REST et MCP | [`backend/customer-service/`](backend/customer-service/), [`backend/ebank-service/`](backend/ebank-service/) |
| Credit Service | Demandes, liaisons Telegram, décisions, outils MCP et événements outbox | [`backend/credit-service/`](backend/credit-service/) |
| Notification Service | Consommation Kafka et notifications client | [`backend/notification-service/`](backend/notification-service/) |
| Chatbot | Dialogue Telegram et appels aux outils MCP | [`backend/ebank-chatbot/`](backend/ebank-chatbot/) |
| Infrastructure | PostgreSQL, Keycloak et Kafka | [`compose.yaml`](compose.yaml), [`infra/`](infra/) |

Le code et les fichiers nécessaires au lancement sont dans le dépôt : configuration des services dans leurs `application.yml`, royaume et comptes fictifs dans [`infra/keycloak/ebank-realm.json`](infra/keycloak/ebank-realm.json), création des bases dans [`infra/postgres/init/`](infra/postgres/init/), variables locales dans [`.env.example`](.env.example) et scripts dans [`scripts/`](scripts/). Les crédits et notifications sont conservés dans PostgreSQL ; les services bancaires historiques utilisent leurs bases H2 locales.

## Schéma d'architecture

```mermaid
flowchart LR
    PERSONNE[Client ou conseiller] --> ANGULAR[Application Angular]
    PERSONNE --> TELEGRAM[Telegram]
    ANGULAR -->|OIDC code et PKCE| KEYCLOAK[Keycloak : identité et rôles]
    ANGULAR -->|JWT et REST : dépôt Web, décision, consultation| GATEWAY[API Gateway]
    TELEGRAM -->|messages| BOT[Chatbot Telegram]
    BOT -->|client interne| KEYCLOAK
    BOT -->|MCP et JWT interne : dépôt Telegram, suivi| CREDIT[Credit Service]
    GATEWAY -->|REST| CREDIT
    GATEWAY -->|REST| NOTIF[Notification Service]
    GATEWAY -->|REST| CUSTOMER[Customer Service]
    GATEWAY -->|REST| ACCOUNT[EBank Service]
    BOT -.->|MCP| CUSTOMER
    BOT -.->|MCP| ACCOUNT
    CREDIT -->|demandes, liaisons, outbox| CREDIT_DB[(PostgreSQL crédit)]
    CREDIT -->|SUBMITTED et DECIDED ; clé = référence| KAFKA[(Kafka : credit.events)]
    KAFKA -->|groupe ebank-notifications| NOTIF
    NOTIF -->|notifications, eventId unique| NOTIF_DB[(PostgreSQL notifications)]
    EUREKA[Eureka] -.-> GATEWAY
    EUREKA -.-> CREDIT
    EUREKA -.-> NOTIF
```

**Parcours Angular.** Le navigateur obtient un jeton auprès de Keycloak, puis passe par la Gateway pour appeler les API REST. Le service crédit prend l'identité du champ `sub` du jeton, jamais d'un identifiant fourni par le navigateur. Le client confirme sa demande avant sa création. Le conseiller utilise le même chemin REST pour consulter et décider.

**Parcours Telegram.** Le client commence par associer son chat à son compte E-Bank depuis une session Angular authentifiée. Le chatbot utilise un jeton de service Keycloak pour appeler les outils MCP du service crédit. Le service retrouve l'identité liée au `chatId`, applique les mêmes règles métier que pour Angular et renvoie la référence créée. Les commandes de suivi passent aussi par MCP.

**Échanges Kafka.** À chaque dépôt ou décision, Credit Service enregistre la demande et un événement outbox dans la même transaction PostgreSQL. Il publie ensuite l'événement dans `credit.events`. Notification Service consomme les événements `DECIDED` et crée une notification pour le client concerné. Cette séparation permet de reprendre la consommation après un arrêt sans perdre la décision.

### Identité et contrôle d'accès

![Connexion au royaume Keycloak E-Bank](docs/screenshots/01-keycloak-login.png)

*La page de connexion du royaume `ebank`. Angular emploie le flux OpenID Connect code avec PKCE. Les services vérifient la signature, l'émetteur, l'audience `ebank-api` et les rôles du jeton. Le rôle `CLIENT` donne accès à ses demandes et notifications ; le rôle `CONSEILLER` donne accès au tableau de bord et aux décisions. Les outils MCP de crédit exigent l'identité du client interne.*

## Parcours fonctionnels et captures

### 1. Associer Telegram au compte bancaire

![Section de liaison Telegram dans l'espace client](docs/screenshots/02-client-telegram-link.png)

*Le client connecté génère un code dans **My credit** puis l'envoie au bot avec `/link CODE`. Le code est à usage unique, expire après dix minutes et seul son condensat SHA-256 est stocké. L'outil MCP `linkTelegram` associe le `chatId` fourni par Telegram au sujet Keycloak du client. Le code affiché dans la capture est masqué.*

Le bot exige cette liaison avant d'accepter un dépôt ou de montrer un historique. Une liaison déjà attribuée à un autre compte est refusée. L'identité du client reste donc la même sur Angular et Telegram.

### 2. Déposer une demande depuis Angular

![Récapitulatif du dépôt de crédit dans Angular](docs/screenshots/03-angular-confirmation.png)

*Le client saisit un montant positif et une durée de 1 à 360 mois. La capture montre le récapitulatif d'une demande de 2 400,00 sur 12 mois. La référence `CR-...` et le statut `PENDING` n'apparaissent qu'après confirmation.*

L'API `POST /credit-requests` crée la demande avec le canal `ANGULAR` et un événement `SUBMITTED`. `GET /credit-requests/mine` ne retourne que les demandes associées au `sub` du client connecté.

### 3. Déposer et suivre une demande depuis Telegram

Après `/link CODE`, le client envoie `/credit`, puis le montant et la durée. Le bot affiche un récapitulatif et attend `CONFIRM`. `/cancel` abandonne le brouillon sans enregistrer de demande. À la confirmation, le bot appelle l'outil MCP `submitTelegramCredit` avec un identifiant de requête stable : si l'appel est repris, la même référence est renvoyée au lieu de créer un doublon. `/mine` liste les demandes du compte lié et `/status CR-...` consulte une référence de ce compte.

![Historique client réunissant les demandes Angular et Telegram](docs/screenshots/04-client-two-channels.png)

*Le même compte fictif `mohammed` retrouve dans Angular la demande Web `CR-4365aa53-a8e9-401e-9bde-457b84c63a1e` et la demande Telegram `CR-14f4a5cc-4cdc-4924-9f4f-15538abd1182`. Le dialogue Telegram a été exercé par le test d'intégration de la vraie machine à états et des vrais outils MCP, avec un identifiant de chat de test. Un brouillon annulé avant `CONFIRM` n'a produit aucune demande.*

### 4. Décider depuis le tableau de bord conseiller

![Tableau de bord du conseiller avant décision](docs/screenshots/05-counselor-before-decision.png)

*Le conseiller voit les demandes issues des deux canaux dans une seule liste, avec leur référence, leur origine et leur statut. Le filtre porte sur la date de dépôt ; ici, les deux demandes du 26 décembre 2026 sont en attente.*

Le tableau de bord calcule les nombres de demandes en attente, acceptées et refusées, ainsi que le délai moyen entre dépôt et décision. Le conseiller choisit une demande, l'accepte ou la refuse et renseigne un motif obligatoire. Une demande déjà décidée ne peut pas être traitée une seconde fois.

![Tableau de bord après acceptation de la demande Telegram](docs/screenshots/06-counselor-after-decision.png)

*Après acceptation de la demande Telegram, la période affiche une demande en attente, une acceptée, aucune refusée et un délai moyen de décision de 37 secondes. La décision crée un événement `DECIDED` dans l'outbox.*

### 5. Voir la décision et recevoir une notification

![Historique du client après la décision](docs/screenshots/07-client-decision-status.png)

*Le client retrouve le statut « Accepted » et le motif de la décision sur la demande Telegram dans **My credit**. L'historique ne contient que les demandes de son compte Keycloak.*

Notification Service consomme l'événement `DECIDED` depuis Kafka et expose la notification dans **Notifications**. Chaque notification est identifiée par `eventId` : rejouer le même événement ne crée pas une deuxième ligne.

![Notification de décision après redémarrage du consommateur Kafka](docs/screenshots/08-notification-after-restart.png)

*Le consommateur était arrêté au moment de la décision. Après son redémarrage, la notification a été reçue. Le rejeu du même événement a laissé une seule notification, ce qui vérifie la reprise et la déduplication.*

## Lancement local

### Prérequis et configuration

Le lancement utilise Docker avec Compose, un JDK 21, Maven 3.9 ou supérieur, Node.js 22 et npm. Les ports `4200`, `8080`, `8761`, `9999`, `5433` et `9092` doivent être disponibles. Le fichier `.env` local est créé à partir de [`.env.example`](.env.example) et n'est pas suivi par Git.

| Variable | Configuration locale | Utilisation |
| --- | --- | --- |
| `EBANK_DB_PASSWORD` | `ebank_dev_password` | PostgreSQL et services Spring |
| `KEYCLOAK_ADMIN_USERNAME` / `KEYCLOAK_ADMIN_PASSWORD` | `admin` / `admin_dev_password` | Administration Keycloak locale |
| `EBANK_INTERNAL_CLIENT_ID` / `EBANK_INTERNAL_CLIENT_SECRET` | `ebank-internal` / valeur de `.env.example` | Jeton des appels internes et MCP |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8080/realms/ebank` | Validation des JWT par les services |
| `CREDIT_DB_URL` / `NOTIFICATION_DB_URL` | `jdbc:postgresql://localhost:5433/ebank_credit` / `jdbc:postgresql://localhost:5433/ebank_notifications` | Bases PostgreSQL des nouveaux services |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Connexion des services Spring à Kafka |
| `TELEGRAM_BOT_TOKEN` | Jeton du bot de démonstration | Réception des messages Telegram réels |

Compose démarre PostgreSQL, Keycloak et Kafka. Au premier démarrage de volumes neufs, PostgreSQL crée les bases des services et Keycloak importe le royaume `ebank` avec ses clients et comptes fictifs. Les applications Java lisent `.env` via le script de démarrage ; Angular se connecte à `localhost:8080` et `localhost:9999`.

### Démarrer l'application

Depuis la racine du dépôt :

```bash
cp .env.example .env
docker compose up -d
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
mvn -f backend/pom.xml package
bash scripts/start-backend.sh
cd frontend
npm install
npm start
```

Ouvrir ensuite `http://localhost:4200`. Le script lance Eureka, Customer Service, EBank Service, Gateway, Credit Service, Notification Service et le chatbot ; il attend la disponibilité de leurs points de contrôle. Les journaux et PID sont écrits dans `.run/`. Le chemin `JAVA_HOME` indiqué correspond à Arch Linux ; l'adapter au chemin du JDK 21 installé sur une autre machine.

| Service | Adresse locale |
| --- | --- |
| Application Angular | `http://localhost:4200` |
| Keycloak | `http://localhost:8080` |
| Eureka | `http://localhost:8761` |
| API Gateway | `http://localhost:9999` |
| Credit Service | `http://localhost:8059` |
| Notification Service | `http://localhost:8060` |
| PostgreSQL | `localhost:5433` |
| Kafka depuis l'hôte | `localhost:9092` |

Depuis la racine du dépôt, pour arrêter l'application après la démonstration :

```bash
bash scripts/stop-backend.sh
docker compose down
```

`docker compose down` conserve les volumes PostgreSQL et Kafka. Leur suppression avec `docker compose down -v` réinitialise les données locales ; le royaume Keycloak et les bases sont alors importés à nouveau au prochain démarrage. Le Config Server figure dans le dépôt, mais le démarrage local utilise les `application.yml` des services.

### Comptes de démonstration

| Identifiant | Mot de passe | Rôle | Utilisation |
| --- | --- | --- | --- |
| `mohammed` | `DemoClient123!` | `CLIENT` | Dépôt Web, liaison Telegram, historique et notifications |
| `iman` | `DemoClient123!` | `CLIENT` | Vérification de l'isolation entre clients |
| `conseiller` | `DemoConseiller123!` | `CONSEILLER` | Tableau de bord et décision |

Ces comptes appartiennent au royaume Keycloak `ebank`. Le client Angular `ebank-web` utilise OIDC code avec PKCE ; les appels du chatbot vers MCP utilisent le client interne `ebank-internal`.

## Configuration et reprise Kafka

Le broker Kafka de [`compose.yaml`](compose.yaml) utilise KRaft avec un seul nœud pour la démonstration. Il annonce `localhost:9092` aux applications démarrées sur l'hôte et `kafka:19092` aux commandes lancées dans les conteneurs. Credit Service déclare le topic `credit.events` avec une partition et une réplique ; la configuration Spring utilise `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`. Notification Service consomme ce topic dans le groupe `ebank-notifications`, avec `auto-offset-reset: earliest`.

| Étape | Comportement |
| --- | --- |
| Dépôt confirmé | Transaction PostgreSQL : demande `PENDING` et événement outbox `SUBMITTED` |
| Décision du conseiller | Transaction PostgreSQL : statut, motif et événement outbox `DECIDED` |
| Publication | Toutes les deux secondes, l'outbox envoie les événements à `credit.events`, avec la référence comme clé et l'acquittement `acks=all` |
| Consommation | Notification Service ignore `SUBMITTED`, conserve `DECIDED` et impose l'unicité de `eventId` |

Si Kafka est temporairement indisponible, l'événement reste dans l'outbox et le prochain passage du publieur le reprend. Si Notification Service est arrêté, le message reste dans Kafka et le consommateur le récupère au redémarrage. La contrainte d'unicité sur `eventId` protège contre une livraison répétée.

Depuis la racine du dépôt, pour voir le topic et vérifier la reprise après une décision :

```bash
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:19092 --list
bash scripts/replay-credit-decision.sh CR-<uuid>
```

Le script de rejeu relit l'événement `DECIDED` publié dans la base de crédit et l'envoie une seconde fois dans `credit.events`. La page **Notifications** doit toujours montrer une seule notification pour cette décision.

## Scénarios à tester

1. **Dépôt Angular.** Se connecter comme `mohammed`, ouvrir **My credit**, saisir un montant et une durée, puis confirmer. Vérifier qu'une référence `CR-...` apparaît avec le canal Web et le statut `PENDING`. Annuler avant confirmation doit laisser l'historique inchangé.
2. **Liaison et dépôt Telegram.** Toujours comme `mohammed`, créer un code de liaison dans **My credit** et envoyer `/link CODE` au bot. Envoyer `/credit`, un montant, une durée et `CONFIRM`. Vérifier que la nouvelle référence apparaît aussi dans l'historique Angular avec le canal Telegram. Refaire un brouillon puis envoyer `/cancel` : aucune nouvelle demande ne doit apparaître.
3. **Suivi Telegram.** Envoyer `/mine` puis `/status CR-...` pour la référence déposée. Les réponses doivent correspondre à l'historique Angular. Une référence d'un autre client doit être refusée.
4. **Décision du conseiller.** Se connecter comme `conseiller`, ouvrir **Dashboard**, filtrer la période du dépôt et choisir une demande. Saisir un motif puis accepter ou refuser. Vérifier les nouveaux compteurs et l'absence d'action de décision sur une demande déjà traitée.
5. **Statut et notification.** Revenir à `mohammed` et actualiser **My credit** et **Notifications**. Le statut et le motif doivent être visibles dans l'historique, puis une notification doit apparaître après consommation de l'événement Kafka.
6. **Isolation et rôles.** Se connecter comme `iman` : les demandes de `mohammed` ne doivent pas apparaître dans **My credit**. Un client ne doit pas accéder au tableau de bord ou à l'API de décision ; un appel sans jeton doit recevoir HTTP 401.
7. **Reprise Kafka.** Arrêter Notification Service avant la décision, décider depuis le tableau de bord, puis redémarrer le service avec `bash scripts/start-backend.sh`. La notification doit apparaître après reprise. Rejouer l'événement avec le script ci-dessus : elle doit rester unique.

La [collection Postman](postman_collection.json) regroupe les API REST et les variables `CLIENT_TOKEN`, `CONSEILLER_TOKEN` et `CREDIT_REFERENCE`. Les jetons utilisateur proviennent du flux OIDC code avec PKCE.

## Vérification automatisée

Depuis la racine du dépôt :

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
mvn -f backend/pom.xml test
mvn -f backend/pom.xml package
cd frontend
npm install
npm run build
```

Les tests Java couvrent les règles de montant et de durée, l'identité et les rôles, la liaison Telegram, la confirmation explicite, l'idempotence des reprises, l'outbox et la déduplication des notifications. La construction Angular vérifie que l'interface et ses routes compilent. Le scénario d'intégration `TelegramLiveIntegrationTest` peut aussi être exécuté contre les services locaux pour traverser le dialogue, MCP, Keycloak, PostgreSQL et Kafka :

```bash
EBANK_LIVE_TEST=true \
EBANK_E2E_CHAT_ID=123456789 \
EBANK_E2E_LINK_CODE=<code-à-usage-unique> \
mvn -f backend/pom.xml -pl ebank-chatbot -Dtest=TelegramLiveIntegrationTest test
```

### Résultats de la démonstration

| Vérification | Résultat observé |
| --- | --- |
| Appel crédit sans jeton | HTTP 401 |
| Client `iman` consultant les demandes de `mohammed` | Historique vide ; accès au détail refusé avec HTTP 403 |
| Client appelant le tableau de bord ou l'API de décision | HTTP 403 |
| Appel MCP crédit sans jeton ou avec un jeton client | HTTP 401 ou 403 selon le cas |
| Brouillon Telegram annulé avant `CONFIRM` | Aucune demande créée |
| Dépôts Web et Telegram du même client | Deux références visibles dans le même historique |
| Décision après arrêt puis redémarrage de Notification Service | Notification reçue après reprise ; une seule ligne après rejeu Kafka |

Les captures ci-dessus documentent l'interface et les résultats du scénario exécuté le 26 décembre 2026. Les références visibles appartiennent aux données fictives de cette démonstration ; un nouveau lancement crée de nouvelles références.
