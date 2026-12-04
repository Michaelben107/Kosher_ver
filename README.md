# Version cachère – configuration sur le téléphone

Variante « libre-service » du Gardien : le **PC installe l'appli une fois**, puis **sur le téléphone**
un écran de configuration s'affiche — la personne choisit ses applis et le Wi-Fi / 4G, valide, et
**l'écran disparaît**. Il reste un téléphone filtré et verrouillé.

Même famille que le Gardien (`com.qin.gardien`) : l'**appli PC du Gardien** peut gérer ce téléphone
ensuite (ajouter/enlever des applis), avec le code PIN.

## Déroulé

1. **PC** : téléphone réinitialisé → installer l'appli → la rendre propriétaire → poser un code PIN →
   lancer l'écran de configuration (`am start … /.SetupActivity`).
2. **Téléphone** : la personne coche ses applis (catalogue) et choisit Wi-Fi / données mobiles.
3. Validation → les applis s'installent **en silence** (propriétaire de l'appareil), le téléphone se
   **verrouille**, et l'écran de configuration **ne revient plus** (code PIN requis pour changer).

## Catalogue

`android/app/src/main/assets/catalog.json` : la liste des applis proposées. Chaque entrée pointe vers
l'**APK officiel** de l'éditeur (`url`). On n'héberge jamais soi-même les applis des autres. Une entrée
sans `url` est affichée mais marquée « source à configurer ».

## Wi-Fi et données mobiles

Configurables à l'installation et modifiables ensuite (commande `NETWORK`). Comme propriétaire de
l'appareil, on empêche l'utilisateur de rallumer ce qui est coupé. La coupure réelle de la radio dépend
du téléphone ; le filtrage reste le vrai garde-fou.

## Tests

- `android/app/src/test/` : JUnit (code PIN, paquets).
- `e2e/test_setup.py` : sur émulateur Android 12 et 13 — installation + propriétaire, écran de
  configuration, installation silencieuse d'une appli du catalogue, verrouillage, disparition de l'écran.

## À venir

- Filtrage **local** par liste blanche de domaines (VpnService) et inspection d'écran
  (AccessibilityService) — **sans** envoyer le contenu de personne vers un serveur.
- Empaquetage de l'installeur PC dédié.

## Crédits

La liste de mots de base provient de « List of Dirty, Naughty, Obscene and Otherwise Bad Words »
(Shutterstock), sous licence **Creative Commons Attribution 4.0** — anglais, français, arabe, russe,
espagnol. L'hébreu n'y figure pas : l'administrateur ajoute les termes hébreux (liste add-only).

## Sécurité / principe

Filtre **consenti et local**. On ne construit pas d'interception du trafic chiffré (HTTPS) ni de
collecte des messages ou de la navigation des gens vers un serveur.
