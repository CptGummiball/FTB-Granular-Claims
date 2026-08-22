# Phase 4 – Testmatrix

Testumgebung: Fabric 1.21.1, Fabric API ≥ 0.102.1, Architectury 13.0.8, FTB Library 2101.1.35, FTB Teams 2101.1.10, FTB Chunks 2101.1.21; optional Waystones 21.1.x (+ Balm) und Easy NPC 7.8.x (Fabric).

Legende Spielertypen:

| Kürzel | Bedeutung |
|---|---|
| OWN | Team-Owner des Claims |
| MEM | Team-Mitglied |
| ALLY | Verbündeter (FTB Teams Ally; `ALLY_MODE=default`) |
| PUB | Fremder Spieler |
| PUB+A | Fremder Spieler mit Player-Override ALLOW auf der getesteten Permission |
| MEM−D | Team-Mitglied mit Player-Override DENY auf der getesteten Permission |
| OP | Operator mit `/ftbchunks admin bypass_protection` aktiv |

Erwartung „✔" = Aktion funktioniert, „✖" = Aktion wird serverseitig verhindert (Actionbar-Hinweis, kein Item-/Inventarverlust, kein Ghost-Block, kein Desync).

## 0. Regressionstest ohne granulare Regeln (Frischinstallation)

Alle Permissions auf DEFAULT: Verhalten muss exakt FTB Chunks 2101.1.21 entsprechen (kombinierter Edit/Interact-Modus, Entity-Interact-Modus, Nonliving-Attack-Modus, PvP-Modus, Fake-Player-Regeln, Wildnis-Regeln). Stichproben: PUB kann in fremdem Claim nichts abbauen/platzieren/benutzen; Tiere kann PUB weiterhin schlagen (FTB schützt Lebendes nicht – bewusst unverändert bei DEFAULT).

## 1. Blockaktionen

Konfiguration (Team-Defaults des Claim-Teams):

```text
BREAK_BLOCK  = TEAM
PLACE_BLOCK  = TEAM
OPEN_CONTAINER = ALLIES
USE_DOOR     = PUBLIC
USE_BUTTON   = PUBLIC
USE_MACHINE  = ALLIES
USE_WAYSTONE = PUBLIC
INTERACT_BLOCK = ALLIES
```

| Aktion | OWN | MEM | ALLY | PUB | PUB+A | MEM−D | OP |
|---|---|---|---|---|---|---|---|
| Stein abbauen (`BREAK_BLOCK`) | ✔ | ✔ | ✖ | ✖ | ✔ | ✖ | ✔ |
| Cobblestone platzieren (`PLACE_BLOCK`) | ✔ | ✔ | ✖ | ✖ | ✔ | ✖ | ✔ |
| Truhe öffnen (`OPEN_CONTAINER`) | ✔ | ✔ | ✔ | ✖ | ✔ | ✖ | ✔ |
| Tür benutzen (`USE_DOOR`) | ✔ | ✔ | ✔ | ✔ | ✔ | ✖ | ✔ |
| Knopf drücken (`USE_BUTTON`) | ✔ | ✔ | ✔ | ✔ | ✔ | ✖ | ✔ |
| Werkbank/Ofen (`USE_MACHINE`) | ✔ | ✔ | ✔ | ✖ | ✔ | ✖ | ✔ |
| Waystone benutzen (`USE_WAYSTONE`) | ✔ | ✔ | ✔ | ✔ | ✔ | ✖ | ✔ |
| Wasser aufnehmen (`PICKUP_FLUID`→`BREAK_BLOCK`) | ✔ | ✔ | ✖ | ✖ | ✔* | ✖ | ✔ |
| Wasser platzieren (`PLACE_FLUID`→`PLACE_BLOCK`) | ✔ | ✔ | ✖ | ✖ | ✔* | ✖ | ✔ |

\* Override auf der jeweiligen Fluid-Permission bzw. deren Parent.

Zusatzprüfungen je ✖-Fall: Hotbar-Stack unverändert (Held-Item-Resync), keine Client-Geisterblöcke, Container-GUI öffnet nicht, kein Sound-Doppelklick.

## 2. Kritischer BlockItem-Test (§25/§72 der Anforderung)

```text
USE_WAYSTONE = PUBLIC
PLACE_BLOCK  = TEAM
```

| Schritt | Erwartung |
|---|---|
| PUB hält **Cobblestone**, Rechtsklick auf Waystone | Waystone-Auswahl-GUI öffnet (Phase `USE_BLOCK` → `USE_WAYSTONE=PUBLIC`); **keine** Platzierungsprüfung |
| PUB hält Cobblestone, Rechtsklick auf Waystone-**Seitenfläche**, Ziel wäre Platzierung neben der Waystone | GUI öffnet trotzdem (Klick trifft Waystone → `use` konsumiert den Klick) |
| PUB platziert Cobblestone gegen normalen Stein im Claim | ✖ (Phase `PLACE` → `PLACE_BLOCK=TEAM`); Block erscheint nicht, Stackgröße unverändert |
| MEM wiederholt beides | Waystone ✔, Platzieren ✔ |
| Gegenprobe FTB pur (Mod entfernt): PUB + Cobblestone + Waystone | blockiert – beweist, dass unsere Mod den Fabric-Workaround gezielt ersetzt |

## 3. Entity-Aktionen – Basis

Konfiguration:

```text
ATTACK_MOB      = PUBLIC
INTERACT_ANIMAL = PUBLIC
ATTACK_ANIMAL   = TEAM
INTERACT_VILLAGER = PUBLIC   (TRADE_VILLAGER = DEFAULT → INTERACT greift)
ATTACK_VILLAGER = NOBODY
INTERACT_EASY_NPC = PUBLIC
ATTACK_EASY_NPC = NOBODY
```

| Aktion | OWN | MEM | ALLY | PUB | PUB+A | OP |
|---|---|---|---|---|---|---|
| Zombie schlagen (`ATTACK_MOB`) | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Kuh füttern/melken (`INTERACT_ANIMAL`) | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Kuh schlagen (`ATTACK_ANIMAL`) | ✔ | ✔ | ✖ | ✖ | ✔ | ✔ |
| Kuh züchten (2× Weizen) | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Villager-Handel öffnen | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Villager schlagen (`ATTACK_VILLAGER=NOBODY`) | ✖ | ✖ | ✖ | ✖ | ✔¹ | ✔ |
| Easy NPC Rechtsklick → Dialog | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Easy NPC Trading-Screen | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Easy NPC Action (konfigurierte NPC-Action) | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Easy NPC schlagen (`ATTACK_EASY_NPC=NOBODY`) | ✖ | ✖ | ✖ | ✖ | ✔¹ | ✔ |

¹ Player-Override ALLOW schlägt Chunk-/Team-Regel (dokumentierte Priorität) – auch bei NOBODY.

## 4. Wichtigster NPC-Test (§69)

```text
INTERACT_EASY_NPC = PUBLIC
ATTACK_EASY_NPC   = NOBODY
BREAK_BLOCK = TEAM
PLACE_BLOCK = TEAM
```

PUB betritt den Claim:

| Test | Erwartung |
|---|---|
| Rechtsklick auf Easy NPC | Dialog öffnet vollständig (Easy-NPC-eigene GUI, unverändert) |
| Handel im Dialog auslösen | Trading-Screen funktioniert, Trades einmalig, kein Doppel-Trigger |
| NPC-Action (z. B. Command-Action) | läuft genau einmal |
| Linksklick/Schwertangriff auf NPC | ✖ bereits beim Schwingen (kein Schaden, keine Knockback-Animation serverseitig) |
| Bogenschuss auf NPC | Pfeil trifft, Schaden ✖ (`ALLOW_DAMAGE` – Angreifer-Attribution) |
| Rechtsklick mit Cobblestone in Hand auf NPC | Dialog öffnet (kein Place-Fehlalarm) |
| Block neben NPC abbauen als PUB | ✖ |

Wichtig: FTB Chunks' `Entity Interaction = ALLIES/PRIVATE` (Team-Property) darf den Dialog NICHT blockieren — unsere `INTERACT_EASY_NPC=PUBLIC`-Regel überschreibt die FTB-Entscheidung nachweislich (Interception in `shouldPreventInteraction`).

## 5. Tiere-Test (§70) & Mob-Test (§71)

Exakt wie in der Anforderung; zusätzlich:

| Spezialfall | Erwartung |
|---|---|
| Hoglin (Animal **und** Enemy) | zählt als HOSTILE_MOB → `ATTACK_MOB` |
| Wolf (gezähmt, fremder Besitzer) | TAMEABLE_ANIMAL → `ATTACK_ANIMAL` |
| Pferd reiten (`INTERACT_ANIMAL`) | Interact-Regel entscheidet |
| Eisengolem | GOLEM → generische `ATTACK_ENTITY`-Kette |
| Fledermaus | AMBIENT → generische Kette |
| Axolotl (WaterAnimal) | `INTERACT_ANIMAL`/`ATTACK_ANIMAL` |

## 6. Indirekte Angriffe (§53/§54) – dokumentierter Schutzumfang

Ziel-NPC/Tier in Claim mit `ATTACK_* = NOBODY`; Angreifer PUB außerhalb/innerhalb:

| Quelle | geschützt? | Mechanismus |
|---|---|---|
| Schwert/Faust | ✔ | `AttackEntityCallback` (vor Schadensberechnung) |
| Pfeil (Bogen/Armbrust) | ✔ | `ALLOW_DAMAGE`, `DamageSource.getEntity()` = Schütze |
| Trident | ✔ | wie Pfeil |
| Wurftrank (Schaden) | ✔ | Quelle = Werfer |
| Vom Spieler gezündetes TNT | ✔ | Explosionsquelle = Spieler |
| Gezähmter Wolf des Angreifers | ✔ | `OwnableEntity.getOwner()` |
| Feuer/Lava/Kaktus/Fall | ✖ (bewusst) | keine Spieler-Attribution; dokumentierte Grenze |
| Creeper-Explosion | ✖ (bewusst) | Mob-Schaden bleibt FTB-`ALLOW_MOB_GRIEFING`-Thema |

Easy NPCs sind zusätzlich durch ihre eigene Standard-Unverwundbarkeit geschützt (Combat-Attribut `isAttackableByPlayers=false`), unabhängig von unserer Schicht.

## 7. Vererbungs-Test (§73)

Team-Default: `INTERACT_EASY_NPC=PUBLIC`, `ATTACK_EASY_NPC=NOBODY`; Chunk ohne Override.

1. PUB: Dialog ✔, Angriff ✖. Quelle laut `/ftbgc chunk permission get interact_easy_npc`: `Team Default`.
2. Chunk-Override `INTERACT_EASY_NPC=ALLIES` setzen (GUI oder Command).
3. ALLY: Dialog ✔. PUB: Dialog ✖. Angriff für beide weiterhin ✖ (Team-Default NOBODY unangetastet).
4. GUI-Anzeige: Wert zeigt „Verbündete" (Chunk-Override); `ATTACK_EASY_NPC` zeigt „Standard (Team: Niemand)".
5. `Reset to Team Default` (Wert „Standard" wählen) → Verhalten wie Schritt 1.

## 8. Spieler-Override-Test (§74)

Chunk: `INTERACT_EASY_NPC=ALLIES`. Steve ist PUB.

1. `/ftbgc chunk player Steve permission set interact_easy_npc allow`
2. Steve: Dialog ✔. Anderer PUB: ✖.
3. `/ftbgc chunk player Steve permissions` zeigt genau diesen Override.
4. `/ftbgc chunk player Steve reset` → Steve wieder ✖.
5. Negativ-Override: MEM mit `break_block deny` kann trotz Teamzugehörigkeit nicht abbauen.

## 9. Spezifischste-Regel-Tests (§9)

| Konfiguration | Test | Erwartung |
|---|---|---|
| `INTERACT_ENTITY=NOBODY`, `INTERACT_NPC=PUBLIC`, `INTERACT_EASY_NPC=DEFAULT` | PUB klickt Easy NPC | ✔ (Kette: easy_npc→npc: PUBLIC terminiert) |
| `INTERACT_NPC=PUBLIC`, `INTERACT_EASY_NPC=ALLIES` | PUB klickt Easy NPC | ✖ (spezifischere Regel gewinnt, auch restriktiv) |
| dieselbe | ALLY klickt Easy NPC | ✔ |
| `ATTACK_ENTITY=PUBLIC`, `ATTACK_ANIMAL=TEAM` | PUB schlägt Kuh | ✖ |
| dieselbe | PUB schlägt Eisengolem | ✔ (GOLEM nutzt generische Kette) |

## 10. Items

`DROP_ITEM=TEAM`, `PICKUP_ITEM=TEAM`, `USE_ITEM=DEFAULT`:

| Test | PUB | MEM |
|---|---|---|
| Q-Drop im Claim | ✖ (Item bleibt im Inventar, Hotbar-Resync) | ✔ |
| Strg+Q (Stack) | ✖ | ✔ |
| Item im Claim aufheben | ✖ (Item bleibt liegen) | ✔ |
| Enderperle werfen (`USE_ITEM` auf NOBODY setzen) | ✖ | ✖ |
| Essen (bei `USE_ITEM=DEFAULT`) | ✔ (FTB-Food-Whitelist) | ✔ |

## 11. GUI ⇄ Command-Parität

Jede dieser Operationen einmal per GUI und einmal per Command ausführen; Ergebnis muss identisch sein (gleiche Storage-Datei, gleiche Anzeige in beiden Oberflächen):

1. Team-Default setzen: FTB Teams → Settings → „Granulare Claim-Berechtigungen" vs. `/ftbgc team permission set …`
2. Chunk-Override setzen: Map-Rechtsklick → Granular Permissions vs. `/ftbgc chunk permission set …`
3. Chunk-Reset: Kontextmenü „Reset" vs. `/ftbgc chunk permissions reset`
4. Player-Override anlegen/ändern/löschen: Player-Overrides-Screen vs. `/ftbgc chunk player …`
5. Anzeige „Quelle" (Team Default / Chunk Override) stimmt zwischen GUI-Wertetext, `permission get` und Inspect überein.

## 12. Sicherheit / Manipulation

| Test | Erwartung |
|---|---|
| Modifizierter Client sendet `UpdateChunkPermissions` für fremden Claim | Server verweigert („no permission"), keine Datenänderung |
| `UpdateChunkPermissions` für ungeclaimten Chunk | „not claimed", keine Änderung |
| Unbekannte Permission-ID / Wert im Paket | Eintrag wird ignoriert |
| PUB (kein Officer) öffnet GUI über gefälschtes Request-Paket | Fehlermeldung, keine Daten geleakt |
| Nicht-OP ruft `/ftbgc admin …` | Command nicht sichtbar/verweigert |

## 13. Persistenz & Lifecycle

1. Overrides setzen → Server-Neustart → Werte identisch (`world/ftb_granular_claims/<team>.json`, `dataVersion: 1`).
2. Chunk unclaimen → Datei verliert den Chunk-Eintrag; erneutes Claimen startet mit Team-Defaults.
3. Team löschen/verlassen → FTB-Teams-Verhalten unverändert; verwaiste Datei stört nicht.
4. `/ftbgc admin reload` nach Änderung an `groups.json` → neue Gruppen greifen ohne Neustart (Klassifikations-Caches geleert).
5. Datapack-Reload (`/reload`) → Tag-basierte Gruppen weiterhin korrekt.

## 14. Inspect-Modus

`/ftbgc admin inspect`, dann:

1. Klick auf Waystone mit Cobble in Hand → Report zeigt `Detected Action: INTERACT_BLOCK`-Kette mit `use_waystone` als Match, Quelle, Endergebnis; Aktion selbst blockiert.
2. Klick auf Easy NPC → `Detected Category: EASY_NPC`, Kette `interact_easy_npc → interact_npc → interact_entity`.
3. Angriff auf Easy NPC → `ATTACK_ENTITY`-Kette mit `attack_easy_npc`-Match.
4. Klick in Wildnis → „not claimed (wilderness…)".
5. Erneut `/ftbgc admin inspect` → Modus aus, normale Interaktion wieder möglich.

## 15. GUI-Schließverhalten (Regression zu v1.0.0)

Chunk-Permission-Editor und Spieler-Override-Editor (beide `EditConfigScreen`-basiert):

| Aktion | Erwartung |
|---|---|
| Accept ohne Änderungen | Screen schließt, zurück zum vorherigen Screen (Karte/Claim-Screen bzw. Spielerliste) |
| Accept mit Änderungen | Änderungen werden gesendet, Screen schließt, GUI zeigt beim erneuten Öffnen den neuen Serverstand |
| Cancel ohne Änderungen | Screen schließt sofort, nichts wird gesendet |
| Cancel mit Änderungen | Bestätigungsdialog „Ungespeicherte Änderungen": **Ja** → schließt ohne Speichern; **Nein** → zurück in den Editor, Änderungen bleiben in der Maske |
| ESC | verhält sich wie Cancel (inkl. Bestätigungsdialog bei Änderungen) |
| Spieler-Overrides-Liste: ESC | schließt zurück zum vorherigen Screen |

(v1.0.0 hatte hier den Fehler, dass `EditConfigScreen.autoclose` standardmäßig `false` ist und der Screen sich ohne `setAutoclose(true)` nie selbst schließt.)

## 16. Performance-Stichproben

- 200 Spieler-Overrides + 50 Chunk-Overrides: Klick-Latenz unverändert (Auflösung = wenige Map-Lookups, keine Tick-Arbeit).
- Spieler steht auf Item bei `PICKUP_ITEM=NOBODY`: keine Log-Spam, keine messbare TPS-Last.
- Druckplatten-Dauerkontakt: identisch.
