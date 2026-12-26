# E-Bank Suite

E-Bank Suite complète une application bancaire en microservices avec un parcours de demande de crédit. Un client dépose sa demande depuis Angular ou le chatbot Telegram. Le conseiller prend une décision motivée; le client retrouve le statut et la notification dans son espace. L'extension retenue permet aussi de consulter le suivi de ses demandes depuis le chatbot.

Le projet réunit Angular, Spring Boot, Spring Cloud Gateway et Eureka, Keycloak, MCP, PostgreSQL et Kafka. Les deux parcours partagent le même service de crédit, les mêmes règles métier et le même tableau de bord conseiller.

## Fonctionnalités

- Dépôt de crédit confirmé depuis Angular ou Telegram, avec historique commun par client.
- Liaison du chat Telegram à une identité Keycloak vérifiée et suivi des demandes par MCP.
- Décision motivée du conseiller et tableau de bord filtrable par période.
- Événements de crédit publiés par outbox dans Kafka et notifications sans doublon.
- Droits appliqués côté serveur aux API REST et MCP.

## Architecture des deux parcours

```mermaid
flowchart LR
    KC[Keycloak<br/>OIDC et rôles] -->|connexion| UI[Angular<br/>client et conseiller]
    UI -->|JWT| GW[API Gateway]
    GW -->|REST| CREDIT[Credit Service]
    TG[Telegram] --> BOT[Chatbot]
    BOT -->|MCP et JWT interne| CREDIT
    CREDIT -->|demandes, liaisons et outbox| DB[(PostgreSQL crédit)]
    CREDIT -->|SUBMITTED et DECIDED<br/>clé = référence| KAFKA[(Kafka credit.events)]
    KAFKA --> NOTIF[Notification Service]
    NOTIF --> NDB[(PostgreSQL notifications)]
    GW -->|consultation| NOTIF
    GW --> CUSTOMER[Customer Service]
    GW --> ACCOUNT[EBank Service]
    ACCOUNT -->|OpenFeign| CUSTOMER
    BOT -.->|MCP| CUSTOMER
    BOT -.->|MCP| ACCOUNT
    EUREKA[Eureka] -.-> GW
    EUREKA -.-> CREDIT
    EUREKA -.-> NOTIF
```

*Angular utilise les API REST via la Gateway. Le chatbot appelle les outils de crédit par MCP. Keycloak fournit l'identité et les rôles; le service crédit conserve les demandes et publie les événements qui alimentent les notifications.*

## Connexion et identité du client

![Page de connexion Keycloak du royaume E-Bank.](docs/screenshots/01-keycloak-login.png)

*La connexion passe par Keycloak avec le flux OpenID Connect code et PKCE. Les API utilisent le sujet `sub` du jeton pour retrouver le client. Les rôles `CLIENT` et `CONSEILLER` sont appliqués par les services, y compris lorsqu'ils sont appelés directement.*

## Liaison du compte Telegram

![Espace Angular montrant la liaison Telegram et les instructions d'association.](docs/screenshots/02-client-telegram-link.png)

*Le client crée un code de liaison depuis sa session Angular authentifiée. Le code est à usage unique, expire après dix minutes et n'est conservé que sous forme de condensat dans la base. Le chatbot associe le chat Telegram à l'identité vérifiée par l'outil MCP `linkTelegram`. Le code visible dans cette capture a été masqué.*

## Dépôt depuis Angular

![Récapitulatif Angular du montant et de la durée avant confirmation du dépôt.](docs/screenshots/03-angular-confirmation.png)

*Le formulaire affiche un récapitulatif avant l'enregistrement. Le dépôt Web illustré porte sur 2 400,00 pour 12 mois. La référence est créée seulement après la confirmation du client.*

## Deux canaux, un même historique

![Historique du même client avec une demande Web et une demande Telegram.](docs/screenshots/04-client-two-channels.png)

*Le compte fictif `mohammed` voit deux demandes distinctes dans son espace : `CR-4365aa53-a8e9-401e-9bde-457b84c63a1e` depuis Angular et `CR-14f4a5cc-4cdc-4924-9f4f-15538abd1182` depuis le parcours Telegram. Le test d'intégration du chatbot a exécuté la collecte du montant, de la durée, le récapitulatif et `CONFIRM` avant l'appel MCP. Un brouillon annulé avant confirmation n'a créé aucune demande.*

## Vue du conseiller avant décision

![Tableau de bord du conseiller avant décision avec les deux demandes en attente.](docs/screenshots/05-counselor-before-decision.png)

*Le conseiller retrouve les deux références et leur canal d'origine. Le filtre porte ici sur le 26 décembre 2026. Les demandes Angular et Telegram alimentent les mêmes indicateurs.*

## Décision et indicateurs

![Tableau de bord après acceptation de la demande Telegram.](docs/screenshots/06-counselor-after-decision.png)

*La demande Telegram a été acceptée avec un motif. Le tableau de bord présente alors une demande en attente, une acceptée, aucune refusée et un délai moyen de décision de 37 secondes. Une demande déjà traitée ne peut pas recevoir une seconde décision.*

## Statut dans l'espace client

![Historique client après la décision du conseiller.](docs/screenshots/07-client-decision-status.png)

*Le client retrouve le statut « Accepted » et le motif sur la demande Telegram. Le même service de crédit valide et conserve les demandes des deux canaux; l'historique client reste limité à son identité vérifiée.*

## Notification et reprise Kafka

![Notification de décision reçue après redémarrage du consommateur.](docs/screenshots/08-notification-after-restart.png)

*Le consommateur de notifications était arrêté lorsque le conseiller a pris sa décision. Après son redémarrage, le client a reçu la notification. Le rejeu du même événement Kafka n'a pas créé de doublon : `eventId` reste unique dans la base des notifications.*

## Vérifications du projet

Les tests Java couvrent les droits, la propriété des demandes, la liaison Telegram, la confirmation explicite, l'idempotence des reprises, la publication outbox et la déduplication des notifications. La démonstration locale a confirmé les deux canaux pour `mohammed`, la décision du conseiller et la reprise Kafka. Le client fictif `iman` ne peut pas consulter la demande de `mohammed` : l'API répond HTTP 403; un client ne peut pas non plus accéder au tableau de bord ou décider.

La configuration locale, les comptes fictifs et les scénarios de test sont documentés dans le [guide d'exécution](docs/guide-execution.md).
