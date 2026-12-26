# E-Bank Suite

Application de banque fictive en microservices : Angular 21, Spring Boot 3.5, Keycloak, PostgreSQL, Kafka et MCP. Un client dépose une demande de crédit depuis Angular ou Telegram; un conseiller la traite et le client reçoit une notification. L'extension choisie est le suivi du statut via Telegram.

- [Rapport technique PDF](docs/rapport.pdf) · [source du rapport](docs/rapport.md)
- [Schéma d'architecture](docs/architecture.svg) · [version Mermaid](docs/architecture.md)
- [Énoncé du travail complémentaire](Projet%20E-Bank%20-%20Suite.pdf)
- [Captures d'écran](#captures-décran)

Le PDF du rapport peut être régénéré avec `python3 -m pip install markdown` puis `python3 scripts/build-report.py` (Chromium requis).

## Prérequis

- Docker et Docker Compose
- JDK 21 et Maven 3.9+
- Node.js 22 et npm
- Une clé OpenAI pour l'ancien assistant conversationnel (le crédit Telegram fonctionne sans elle)
- Un jeton BotFather pour un vrai bot Telegram; sans jeton, le test JVM simule le chat et appelle les vrais outils MCP

La configuration par défaut utilise uniquement des identités et mots de passe de démonstration. Ne réutilisez pas ces secrets hors d'un poste de développement.

## Démarrage local

Depuis la racine du dépôt :

```bash
cp .env.example .env
# Renseigner OPENAI_API_KEY et TELEGRAM_BOT_TOKEN dans .env si ces intégrations sont utilisées.
docker compose up -d
export JAVA_HOME=/chemin/vers/jdk-21
mvn -f backend/pom.xml package
bash scripts/start-backend.sh
cd frontend
npm install
npm start
```

Ouvrez `http://localhost:4200`. Le script démarre Eureka, Customer Service, EBank Service, Gateway, Credit Service, Notification Service et le chatbot; il attend que chaque API soit prête. Les journaux et PID locaux sont dans `.run/`. Pour arrêter les processus Java :

```bash
bash scripts/stop-backend.sh
```

`docker compose down` arrête Keycloak, PostgreSQL et Kafka en conservant leurs volumes. `docker compose down -v` efface toutes les données locales de démonstration. Le Config Server (`backend/config-server`) est facultatif : les services lisent leurs propres fichiers `application.yml`.

| Composant | Adresse locale | Configuration |
| --- | --- | --- |
| Angular | `http://localhost:4200` | Client Keycloak `ebank-web`, code OIDC + PKCE |
| Keycloak | `http://localhost:8080` | Royaume `ebank` importé au premier démarrage |
| Gateway | `http://localhost:9999` | Routes REST explicites |
| Eureka | `http://localhost:8761` | Découverte des services |
| PostgreSQL | `localhost:5433` | Bases `keycloak`, `ebank_credit`, `ebank_notifications` |
| Kafka | `localhost:9092` | Broker KRaft local; port interne `kafka:19092` |
| Credit Service | `http://localhost:8059` | REST et MCP `/mcp` |
| Notification Service | `http://localhost:8060` | Consommation Kafka et API client |

Docker Compose charge `.env` lui-même. `scripts/start-backend.sh` charge également `.env` pour les processus Java. Si vous lancez les modules séparément, exportez les variables du fichier dans leurs shells. Le script d'initialisation PostgreSQL et l'import Keycloak ne s'exécutent qu'à la création de volumes neufs.

### Comptes fictifs

| Compte | Mot de passe | Rôle |
| --- | --- | --- |
| `mohammed` | `DemoClient123!` | `CLIENT` |
| `iman` | `DemoClient123!` | `CLIENT` |
| `conseiller` | `DemoConseiller123!` | `CONSEILLER` |

L'administration Keycloak locale utilise `KEYCLOAK_ADMIN_USERNAME` et `KEYCLOAK_ADMIN_PASSWORD` de `.env`. L'authentification des services internes utilise le client confidentiel `ebank-internal`; son secret de démonstration est `EBANK_INTERNAL_CLIENT_SECRET`.

Changez `EBANK_INTERNAL_CLIENT_SECRET` dans `.env` avant le premier import pour générer votre propre identité de service. Les modifications du fichier de royaume n'écrasent pas un royaume déjà enregistré dans PostgreSQL.

## Parcours client et conseiller

1. Connectez-vous comme `mohammed`. Dans **My credit**, saisissez un montant positif et une durée de 1 à 360 mois, puis choisissez **Review application** et **Confirm submission**. La référence apparaît dans l'historique.
2. Dans le même écran, choisissez **Link Telegram**. Envoyez `/link CODE` au bot avant l'expiration du code (dix minutes). Le code fonctionne une fois. Le statut « Linked » apparaît après un rafraîchissement.
3. Envoyez `/credit` au bot, puis le montant et la durée. Il récapitule la demande; envoyez exactement `CONFIRM` pour déposer. `/cancel` efface un brouillon sans dépôt. `/mine` affiche vos demandes et `/status CR-...` consulte une référence qui vous appartient.
4. Connectez-vous comme `conseiller`. Dans **Dashboard**, filtrez les dépôts par dates UTC, consultez les deux canaux et décidez avec un motif. Le tableau donne les demandes en attente, acceptées, refusées et le délai moyen entre dépôt et décision.
5. Reconnectez `mohammed` pour voir le nouveau statut dans **My credit** et la décision dans **Notifications**.

Le service crédit retrouve l'identité du client depuis le `sub` du JWT pour Angular. Pour Telegram, il la retrouve depuis la liaison vérifiée entre `chatId` et `sub`. Le bot n'enregistre rien avant `CONFIRM`. Chaque confirmation porte un UUID stable : si la réponse du service est perdue, la même confirmation peut être réessayée sans créer une seconde demande.

### APIs et droits

Chaque requête REST requiert un jeton d'accès Keycloak destiné à `ebank-api`. Les mêmes protections s'appliquent à l'accès direct aux ports des services. Le [Postman collection](postman_collection.json) contient les chemins et des variables de jeton; obtenez ces jetons par le flux OIDC code + PKCE.

| Rôle | Méthode et chemin Gateway | Usage |
| --- | --- | --- |
| `CLIENT` | `POST /credit-requests` | `{"amount":2500.00,"durationMonths":12}` |
| `CLIENT` | `GET /credit-requests/mine` | Ses demandes uniquement |
| `CLIENT` | `GET /telegram-link`, `POST /telegram-link` | Statut et code de liaison |
| `CLIENT` | `GET /notifications/mine` | Ses décisions uniquement |
| `CONSEILLER` | `GET /credit-requests?from=YYYY-MM-DD&to=YYYY-MM-DD` | Toutes les demandes de la période |
| `CONSEILLER` | `GET /credit-requests/{reference}` | Détail d'une demande |
| `CONSEILLER` | `GET /credit-requests/dashboard` | Indicateurs; mêmes filtres de dates |
| `CONSEILLER` | `POST /credit-requests/{reference}/decision` | `{"decision":"ACCEPTED","reason":"Motif"}` ou `REJECTED` |
| `CONSEILLER` | `/customers`, `/accounts`, `/chat` | Anciennes fonctions, désormais protégées |
| `ebank-internal` | `/mcp` sur les services | Outils réservés aux appels de service |

Une seconde décision retourne HTTP 409. Le service de crédit crée une référence `CR-<uuid>` et le statut `PENDING` à chaque nouveau dépôt. Les deux canaux alimentent le même tableau de bord.

## Kafka et reprise

Credit Service écrit `SUBMITTED` ou `DECIDED` dans l'outbox de la même transaction que la demande. Un éditeur publie ensuite dans `credit.events`, avec la **référence comme clé Kafka** et un UUID `eventId` par événement. Notification Service consomme les décisions dans sa propre base PostgreSQL et déduplique par `eventId`.

```bash
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:19092 --list
# Après une décision :
bash scripts/replay-credit-decision.sh CR-<uuid>
```

Pour tester la reprise, arrêtez Notification Service avant la décision, redémarrez-le ensuite et consultez **Notifications**. Rejouez le même événement avec le script; le nombre de notifications doit rester inchangé. Le [rapport](docs/rapport.md) donne les références, l'identifiant d'événement et les résultats observés dans la démonstration locale.

## Vérification

```bash
export JAVA_HOME=/chemin/vers/jdk-21
mvn -f backend/pom.xml test
mvn -f backend/pom.xml package
cd frontend && npm run build
```

Les tests Java vérifient les autorisations, la propriété des demandes, le motif et l'unicité des décisions, l'outbox, la liaison Telegram, les reprises idempotentes, l'annulation avant confirmation et la déduplication des notifications. L'exécution contre le stack Docker a aussi vérifié les refus HTTP 401/403, les deux canaux, la décision, le redémarrage du consommateur et le rejeu Kafka.

Le test d'intégration Telegram est facultatif pour `mvn test`, afin de garder les tests ordinaires indépendants de Docker. Avec la stack démarrée, créez un code dans Angular, choisissez un `chatId` de démonstration positif encore non lié, puis exécutez :

```bash
EBANK_LIVE_TEST=true \
EBANK_E2E_CHAT_ID=123456789 \
EBANK_E2E_LINK_CODE=<code-à-usage-unique> \
mvn -f backend/pom.xml -pl ebank-chatbot -Dtest=TelegramLiveIntegrationTest test
```

Ce test utilise la vraie conversation Java et le vrai client MCP, puis vérifie le dépôt confirmé, `/status`, `/mine` et l'absence de dépôt après `/cancel`. Le `chatId` est simulé; la connexion au réseau Telegram nécessite `TELEGRAM_BOT_TOKEN`. Ne réutilisez pas le code après le test.

L'ancien assistant IA de l'écran **AI Assistant** requiert `OPENAI_API_KEY`. Si Discord est activé, configurez `DISCORD_BOT_TOKEN` et `DISCORD_ALLOWED_USER_IDS` (liste d'identifiants Discord séparés par des virgules); sans liste, les commandes `/ask` sont refusées. Les anciennes bases Customer Service et EBank Service restent H2 en mémoire; leurs données sont réinitialisées au redémarrage.

Sans clé OpenAI, le chatbot démarre pour le crédit Telegram, mais l'API `/chat` de l'ancien assistant IA est indisponible.

## Captures d'écran

Captures Chromium de la démonstration locale avec des données fictives, le 26 décembre 2026 :
Le code à usage unique de la capture 02 a été masqué.

| Étape | Capture |
| --- | --- |
| Connexion Keycloak | [01-keycloak-login.png](docs/screenshots/01-keycloak-login.png) |
| Liaison Telegram dans Angular | [02-client-telegram-link.png](docs/screenshots/02-client-telegram-link.png) |
| Récapitulatif et confirmation Angular | [03-angular-confirmation.png](docs/screenshots/03-angular-confirmation.png) |
| Historique client avec les deux canaux | [04-client-two-channels.png](docs/screenshots/04-client-two-channels.png) |
| Tableau de bord avant décision | [05-counselor-before-decision.png](docs/screenshots/05-counselor-before-decision.png) |
| Tableau de bord après décision | [06-counselor-after-decision.png](docs/screenshots/06-counselor-after-decision.png) |
| Statut accepté côté client | [07-client-decision-status.png](docs/screenshots/07-client-decision-status.png) |
| Notification après redémarrage | [08-notification-after-restart.png](docs/screenshots/08-notification-after-restart.png) |

Les captures couvrent l'interface Web; le parcours Telegram simulé est documenté dans le rapport et le test d'intégration. Aucun jeton Telegram réel n'a été fourni pour une capture du réseau Telegram.
