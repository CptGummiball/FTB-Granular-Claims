# FTB Granular Claims

Granulare, serverseitige Permission-Schicht **über** FTB Chunks + FTB Teams für **Fabric 1.21.1 / Java 21**.

FTB Chunks bleibt vollständig zuständig für Claiming, Ownership, Force Loading und die Karte; FTB Teams für Teams, Mitglieder und Allies. Diese Mod fügt ausschließlich die feingranulare Zugriffsentscheidung hinzu — konfigurierbar direkt in der vorhandenen FTB-Oberfläche **und** vollständig per Command.

```text
FTB Chunks          =  Claims · Ownership · Chunk Map · Force Loading
FTB Teams           =  Teams · Members · Allies · Relationships
FTB Granular Claims =  Granulare Zugriffsentscheidung
```

## Was die Mod löst

FTB Chunks kennt auf Fabric nur einen kombinierten „Block Edit/Interact"-Modus — und wertet einen Rechtsklick mit Block in der Hand zusätzlich als Platzierungsversuch. Damit sind Setups wie diese unmöglich; mit dieser Mod sind sie Standard:

- Besucher dürfen **Waystones benutzen**, aber nicht bauen/abbauen — auch mit Cobblestone in der Hand.
- Besucher dürfen **Monster töten**, aber keine **Tiere** und keine **NPCs**.
- Besucher dürfen **Tiere füttern**, aber nicht schlachten.
- Besucher dürfen mit **Villagern handeln** und mit **Easy NPCs** sprechen/handeln, sie aber nicht angreifen.
- Ein **Adventure-Chunk** weicht von den Team-Defaults ab; ein einzelner Spieler bekommt per **Override** Sonderrechte.

## Ebenen & Priorität (verbindlich)

```text
Für jede Permission der Kette (spezifisch → generisch), z. B.
interact_easy_npc → interact_npc → interact_entity:

  1. Spieler-Override (Chunk, UUID)   ALLOW/DENY  → Ende
  2. Chunk-Override   (≠ Default)     auswerten   → Ende
  3. Team-Default     (≠ Default)     auswerten   → Ende
  danach: nächst-generischere Permission

Ganze Kette Default → unverändertes FTB-Chunks-Verhalten (Fallback).
Admin-Bypass (/ftbchunks admin bypass_protection), disable_protection
und Fake-Player-Regeln bleiben komplett bei FTB Chunks.
```

Die **spezifischste gesetzte Regel gewinnt und terminiert** – `interact_easy_npc = ALLIES` schlägt `interact_npc = PUBLIC` auch im Verbots-Fall. Access-Level: `default · public · allies · team · owner · nobody` (Allies nutzen FTBs eigene `isAlly`-Logik inkl. `ALLY_MODE`-Weltconfig).

**Frische Installation = keinerlei Verhaltensänderung**: alle Werte stehen auf Default, bestehende Welten bleiben exakt so geschützt wie zuvor.

## Bedienung

**GUI** (fühlt sich wie FTB an, ist dieselbe Optik):
- **Team-Defaults**: FTB Teams → My Team → **Settings** → Gruppe „Granulare Claim-Berechtigungen".
- **Chunk-Overrides**: Rechtsklick auf einen geclaimten Chunk in der **FTB-Vollbildkarte** → „Granular Permissions" / „Player Overrides" / „Reset" — oder der neue Button im **Claim-Screen** (wirkt auf den aktuellen Chunk).
- Jeder Wert zeigt seine Herkunft: „Standard (Team: Öffentlich)" = geerbt, konkreter Wert = Chunk-Override. „Standard" wählen = Reset auf Team-Default.

**Commands** (volle Parität, gleiche Engine):

```text
/ftbgc chunk permissions                    /ftbgc team permissions
/ftbgc chunk permission get|set|reset …     /ftbgc team permission get|set|reset …
/ftbgc chunk permissions reset
/ftbgc chunk player <Spieler> permissions
/ftbgc chunk player <Spieler> permission set <perm> <allow|deny|default>
/ftbgc chunk player <Spieler> permission reset <perm>
/ftbgc chunk player <Spieler> reset
/ftbgc admin reload | inspect | debug | dump
```

Für die gezielte Diagnose von Tesseract-Transfers gibt es auf dem Diagnose-Branch
`/ftbgc admin tesseract_probe <x> <y> <z>`. Der Befehl zeigt pro Ressourcentyp
den Kanal, die sichtbaren Kanal-Referenzen und die benachbarten Storages an.
Er ändert keine Claim-Berechtigungen. Auf beide Tesseracts im selben geladenen
Chunk angewendet, grenzt er einen fehlenden Fabric-Storage-Lookup von einem
fehlenden Kanal-Ziel ab.

Alles mit Tab-Vervollständigung. `/ftbgc admin inspect`: anklicken → vollständige Auswertungs-Spur (Ziel, Tags, Kategorie, Kette, Quelle, Ergebnis) — das wichtigste Werkzeug für Modpack-Kompatibilität.

## Permissions (25)

| Kategorie | Permissions |
|---|---|
| Blöcke | `break_block` · `place_block` · `interact_block` |
| Container | `open_container` |
| Bedienelemente | `use_door` · `use_trapdoor` · `use_fence_gate` · `use_button` · `use_lever` · `use_pressure_plate` |
| Maschinen | `use_machine` |
| Flüssigkeiten | `place_fluid` · `pickup_fluid` |
| Items | `use_item` · `drop_item` · `pickup_item` |
| Entities | `interact_entity` · `attack_entity` · `interact_mob` · `attack_mob` · `interact_animal` · `attack_animal` |
| NPCs | `interact_npc` · `attack_npc` · `interact_villager` · `trade_villager` · `attack_villager` · `interact_easy_npc` · `attack_easy_npc` |
| Integrationen | `use_waystone` |

Hinweise: Villager-Rechtsklick **ist** in Vanilla der Handel — `trade_villager` regelt daher den Rechtsklick (falls gesetzt), sonst `interact_villager`. Easy-NPC-Dialog, -Trading und -Actions laufen durch dasselbe `mobInteract`-Gate von Easy NPC und werden gemeinsam von `interact_easy_npc` geregelt; die Mod ersetzt keinerlei Easy-NPC-GUI und speichert keine NPC-Daten.

## Mod-Kompatibilität

- **Waystones** (optional): Erkennung rein über Block-Tags (`#waystones:is_teleport_target` u. a., gegen Waystones 21.1.41 verifiziert). FTB XMod Compat (Waystone-Kartenicons) funktioniert unverändert.
- **Easy NPC** (optional): Erkennung über Registry-Namespace `easy_npc` + gecachtem Interface-Check (`de.markusbordihn.easynpc.entity.easynpc.EasyNPC`, nur wenn die Mod geladen ist). Keine Compile-/Runtime-Dependency, keine Classloading-Fehler ohne Easy NPC.
- **Beliebige Mods**: `config/ftb_granular_claims/groups.json` mappt Block-/Entity-IDs und `#tags` auf Permissions (erste Gruppe gewinnt; unbekannte IDs/Tags sind harmlos). Eigene NPC-Mods z. B. per Datapack ins mitgelieferte Tag `#ftb_granular_claims:npcs`.
- **Für Entwickler**: `dev.ftbgc.ftbgranularclaims.api.GranularClaimsApi` (`check`, `can`, `canInteract`, `canAttack`, `registerPermission`).

## Technik (Kurzfassung)

Alle FTB-Chunks-Schutzentscheidungen laufen durch `ClaimedChunkManagerImpl.shouldPreventInteraction`. Genau dort injiziert ein Mixin die granulare Engine: `ALLOW` überstimmt FTBs kombinierten Check (Waystone/NPC funktioniert danach normal weiter), `DENY` verhindert, `PASS` lässt FTB unverändert entscheiden. Drei Phase-Tracking-Mixins (`ServerPlayerGameMode.useItemOn`/`handleBlockBreakAction`, `BlockItem.place`) unterscheiden echte Interaktion, echten Abbau und echte Platzierung — der BlockItem-Workaround von FTB Chunks ist damit für verwaltete Claims obsolet. Angriffe auf lebende Entities (von FTB nicht geschützt) sichern `AttackEntityCallback` + `ServerLivingEntityEvents.ALLOW_DAMAGE` (inkl. Pfeile, Tridents, Spieler-TNT, eigene Haustiere). Details: [docs/ANALYSE.md](docs/ANALYSE.md) · [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md) · [docs/TESTMATRIX.md](docs/TESTMATRIX.md).

Gespeichert wird server-authoritativ pro Team unter `world/ftb_granular_claims/<team-uuid>.json` (`dataVersion`, nur Abweichungen); Team-Defaults liegen als FTB-Teams-Properties in deren Storage/Sync. Der Client entscheidet nie — jede GUI-Änderung wird serverseitig gegen Claim, Team-Rang (≥ Officer oder OP) und Wertebereich validiert.

## Build

```bash
./gradlew build
```

Benötigt Java 21. Ergebnis: `build/libs/ftb-granular-claims-<version>.jar`. Abhängigkeiten (Compile) kommen von `maven.ftb.dev` / `maven.architectury.dev` / `maven.fabricmc.net`; Laufzeit-Dependencies: Fabric API, Architectury, FTB Library, FTB Teams, FTB Chunks (jeweils 1.21.1-Linie, siehe `gradle.properties`).
