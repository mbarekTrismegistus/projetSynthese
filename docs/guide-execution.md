# Guide d'exécution locale

Ce guide rassemble les commandes de lancement et les scénarios techniques de la suite E-Bank. La [présentation du projet](../README.md) montre le parcours et les captures d'écran.

## Environnement

Le projet utilise Docker Compose, JDK 21, Maven 3.9+, Node.js 22 et npm. Les variables de démonstration sont définies dans `.env.example`; `.env` est ignoré par Git. `OPENAI_API_KEY` configure l'assistant IA historique, `TELEGRAM_BOT_TOKEN` le bot Telegram et `DISCORD_BOT_TOKEN` le bot Discord. `DISCORD_ALLOWED_USER_IDS` contient les identifiants Discord autorisés, séparés par des virgules.

Depuis la racine du dépôt :

```bash
cp .env.example .env
docker compose up -d
export JAVA_HOME=/chemin/vers/jdk-21
mvn -f backend/pom.xml package
bash scripts/start-backend.sh
cd frontend
npm install
npm start
```

L'interface se trouve à `http://localhost:4200`. Le script de démarrage lance Eureka, Customer Service, EBank Service, Gateway, Credit Service, Notification Service et le chatbot. Les journaux et PID locaux sont conservés dans `.run/`.

```bash
bash scripts/stop-backend.sh
docker compose down
```

`docker compose down` conserve les volumes. `docker compose down -v` réinitialise les données locales. L'import du royaume Keycloak et les bases PostgreSQL initiales sont créés lors du premier démarrage de volumes neufs. Le Config Server peut être lancé séparément; les services utilisent leur propre `application.yml` dans la configuration par défaut.

## Adresses et comptes fictifs

| Composant | Adresse |
| --- | --- |
| Keycloak | `http://localhost:8080` |
| Gateway | `http://localhost:9999` |
| Eureka | `http://localhost:8761` |
| PostgreSQL | `localhost:5433` |
| Kafka | `localhost:9092`, ou `kafka:19092` depuis Docker |
| Credit Service | `http://localhost:8059` |
| Notification Service | `http://localhost:8060` |

| Compte | Mot de passe | Rôle |
| --- | --- | --- |
| `mohammed` | `DemoClient123!` | `CLIENT` |
| `iman` | `DemoClient123!` | `CLIENT` |
| `conseiller` | `DemoConseiller123!` | `CONSEILLER` |

Le royaume s'appelle `ebank`. Le client Angular `ebank-web` utilise OIDC code + PKCE et ajoute l'audience `ebank-api`. Le client confidentiel `ebank-internal` sert aux appels de service. Les valeurs de démonstration de l'administrateur et du client interne sont dans `.env.example`; elles peuvent être personnalisées dans `.env` avant le premier import.

## Scénario fonctionnel

1. Avec `mohammed`, ouvrir **My credit**, saisir le montant et la durée, puis valider le récapitulatif. La référence apparaît dans l'historique.
2. Créer un code dans la section Telegram du même écran. Envoyer `/link CODE` au bot, puis `/credit`, le montant, la durée et `CONFIRM`. `/cancel` termine un brouillon sans dépôt. `/mine` et `/status CR-...` donnent le suivi.
3. Avec `conseiller`, ouvrir **Dashboard**, filtrer la période, choisir une demande et renseigner le motif de décision.
4. Avec `mohammed`, consulter le nouveau statut dans **My credit** et la décision dans **Notifications**.
5. Avec `iman`, vérifier que l'historique de `mohammed` n'est pas visible; les opérations du conseiller sont refusées au rôle client.

Le [Postman collection](../postman_collection.json) contient les chemins REST et les variables `CLIENT_TOKEN`, `CONSEILLER_TOKEN` et `CREDIT_REFERENCE`. Les jetons sont obtenus par le flux OIDC code + PKCE.

## Kafka et reprise

Credit Service enregistre les événements dans l'outbox et les publie dans `credit.events` avec la référence comme clé. Notification Service conserve les décisions en dédupliquant par `eventId`.

```bash
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:19092 --list
bash scripts/replay-credit-decision.sh CR-<uuid>
```

Le scénario de reprise arrête Notification Service avant la décision, le redémarre après la décision, puis rejoue le même événement. La notification apparaît après redémarrage et reste unique après rejeu.

## Tests

```bash
export JAVA_HOME=/chemin/vers/jdk-21
mvn -f backend/pom.xml test
mvn -f backend/pom.xml package
cd frontend && npm run build
```

Le test d'intégration du dialogue Telegram s'exécute contre les services locaux. Après création d'un code de liaison dans Angular, il vérifie la vraie machine à états Java, les appels MCP, le dépôt confirmé, le suivi et l'annulation avant confirmation :

```bash
EBANK_LIVE_TEST=true \
EBANK_E2E_CHAT_ID=123456789 \
EBANK_E2E_LINK_CODE=<code-à-usage-unique> \
mvn -f backend/pom.xml -pl ebank-chatbot -Dtest=TelegramLiveIntegrationTest test
```

Le rapport peut être reconstruit depuis `docs/rapport.md` avec Chromium et le module Python `markdown` :

```bash
python3 -m pip install markdown
python3 scripts/build-report.py
```
