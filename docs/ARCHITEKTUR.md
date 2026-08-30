# Phase 2 – Architektur

Mod-ID: `ftb_granular_claims` · Package-Root: `dev.ftbgc.ftbgranularclaims` · Command-Root: `/ftbgc`

## Package Structure

```
dev.ftbgc.ftbgranularclaims
├── FTBGranularClaims             Mod-Initializer (Server-/Common-Logik)
├── api/
│   ├── GranularClaimsApi         öffentliche API (check/can/register…)
│   ├── ClaimPermission           Permission-Definition (id, Kategorie, Parent, Default)
│   ├── AccessLevel               DEFAULT/PUBLIC/ALLIES/TEAM/OWNER/NOBODY
│   ├── OverrideValue             DEFAULT/ALLOW/DENY (Spieler-Overrides)
│   ├── PermissionDecision        ALLOW/DENY/PASS
│   ├── PermissionCategory        GUI-/Registry-Kategorien
│   └── PermissionContext         Kontext (player, level, pos, hand, stack, entity, actionType)
├── permission/
│   ├── PermissionRegistry        zentrale Registry (geordnete Map, Parent-Ketten)
│   ├── Permissions               alle Built-in-Permissions
│   ├── PermissionService         eine Fassade für GUI+Commands+Events (KEINE doppelte Logik)
│   ├── PermissionResolver        Auflösungsalgorithmus (Kette, Ebenen, Relationship)
│   ├── ActionType                BREAK/PLACE/INTERACT_BLOCK/USE_ITEM/…
│   └── InteractionPhase          Thread-Local-Phasenstack (USE_BLOCK/BREAK/PLACE);
│                                 primär auf Paketebene gepflegt (ANALYSE §4)
├── target/
│   ├── PermissionTargetResolver  Kontext → konkrete Permission-Kette
│   ├── BlockClassifier           Block → Permission (Gruppen, Tags, Heuristik; Cache)
│   ├── EntityClassifier          Entity → Kategorie (Gruppen, Compat, Hierarchie; Cache)
│   └── EntityCategory            PLAYER/HOSTILE_MOB/PASSIVE_ANIMAL/…/EASY_NPC/…
├── integration/
│   ├── ftbteams/TeamPropertyBridge   EnumProperty-Registrierung + Lesen/Schreiben der Team-Defaults
│   └── easynpc/EasyNpcCompat         Namespace- + Reflection-Erkennung, keine Dependency
│       (Waystones braucht keine Code-Compat: reine Tag-Gruppen in groups.json;
│        FTB-Chunks-Zugriffe laufen direkt über FTBChunksAPI in Resolver/Service)
├── storage/
│   ├── ClaimsStorage             pro Team eine JSON-Datei (world/ftb_granular_claims/…)
│   ├── TeamClaimData             Chunk-Overrides + Spieler-Overrides eines Teams
│   └── ChunkPermissionData       Overrides eines Chunks
├── network/                       CustomPacketPayloads + Server-Handler (Validierung!)
├── command/                       /ftbgc … (Brigadier, Suggestions, volle Parität)
├── debug/InspectManager           /ftbgc admin inspect – Debug-Overlay per Chat
├── config/GroupsConfig            konfigurierbare Block-/Entity-Gruppen (JSON)
├── event/                         Fabric-Event-Hooks (Attack, Damage, Lifecycle)
├── mixin/ (+ mixin/client/)       siehe ANALYSE §15
└── client/
    ├── FTBGranularClaimsClient    Client-Initializer
    └── gui/                       ChunkPermissionsScreen-Flow (FTB-Library-Bausteine)
```

## Permission Model

`ClaimPermission` = (`id`, `PermissionCategory`, `parent`, Beschreibung via Lang-Key). Die Parent-Kette definiert die Spezifitätshierarchie, z. B.:

```
INTERACT_EASY_NPC → INTERACT_NPC → INTERACT_ENTITY
ATTACK_ANIMAL     → ATTACK_ENTITY
TRADE_VILLAGER    → INTERACT_VILLAGER → INTERACT_NPC → INTERACT_ENTITY
USE_WAYSTONE      → INTERACT_BLOCK
OPEN_CONTAINER    → INTERACT_BLOCK
```

Built-ins (29):

| Kategorie | Permissions |
|---|---|
| Blocks | `break_block`, `place_block`, `interact_block` |
| Containers | `open_container` |
| Controls | `use_door`, `use_trapdoor`, `use_fence_gate`, `use_button`, `use_lever`, `use_pressure_plate` |
| Machines | `use_machine` |
| Integrations | `use_waystone` |
| Fluids | `place_fluid`, `pickup_fluid` |
| Items | `use_item`, `drop_item`, `pickup_item` |
| Entities | `interact_entity`, `attack_entity` |
| Mobs | `interact_mob`, `attack_mob` |
| Animals | `interact_animal`, `attack_animal` |
| NPCs | `interact_npc`, `attack_npc`, `interact_villager`, `trade_villager`, `attack_villager` |
| Easy NPC | `interact_easy_npc`, `attack_easy_npc` |

Werte: Team-Default & Chunk-Override = `AccessLevel` (DEFAULT/PUBLIC/ALLIES/TEAM/OWNER/NOBODY), Spieler-Override = `OverrideValue` (DEFAULT/ALLOW/DENY).

## Permission Resolution Flow (verbindlich dokumentierte Priorität)

Für eine Aktion wird zuerst die Permission-**Kette** bestimmt (spezifisch → generisch), dann:

```
1. FTB-Admin-Bypass (/ftbchunks admin bypass_protection), DISABLE_PROTECTION,
   Fake-Player, Wildnis            → wir mischen uns nicht ein (FTB-Verhalten)
2. Für jede Permission P der Kette (spezifisch zuerst):
   a. Spieler-Override (dieser Chunk, diese UUID, P): ALLOW/DENY → ENDE
   b. Chunk-Override (P ≠ DEFAULT):   AccessLevel vs. Beziehung → ALLOW/DENY → ENDE
   c. Team-Default  (P ≠ DEFAULT):    AccessLevel vs. Beziehung → ALLOW/DENY → ENDE
   d. alles DEFAULT → nächstes (generischeres) P
3. Ganze Kette DEFAULT → PASS → unveränderte FTB-Chunks-Logik (Fallback)
```

Wichtige Eigenschaften:
- **Die spezifischste gesetzte Regel gewinnt und terminiert** — `INTERACT_EASY_NPC=ALLIES` schlägt `INTERACT_NPC=PUBLIC` (auch im Deny-Fall).
- Innerhalb einer Permission gilt: Spieler-Override > Chunk-Override > Team-Default.
- `AccessLevel`-Auswertung: `PUBLIC`→jeder · `ALLIES`→`ChunkTeamData.isAlly` (inkl. FTBs `ALLY_MODE`-Weltconfig) · `TEAM`→`isTeamMember` · `OWNER`→`TeamRank.OWNER` · `NOBODY`→niemand (Admin-Bypass greift in Schritt 1).
- Frische Installation: alles DEFAULT → Verhalten zu 100 % wie FTB Chunks heute (sicherheitsorientiert, keine plötzlich offenen Welten).

## Entity Classification

Reihenfolge (Cache pro `EntityType`, invalidiert bei Datapack-Reload/Config-Reload):

```
1. Konfigurierte entity_groups (IDs + #tags)  → Gruppe liefert Interact-/Attack-Permission direkt
2. EasyNpcCompat: Namespace "easy_npc" ODER instanceof EasyNPC (Reflection-Cache) → EASY_NPC
3. AbstractVillager                            → VILLAGER
4. Vanilla-Interface Npc                       → NPC
5. Player                                      → PLAYER (nicht von uns verwaltet; PvP bleibt FTB)
6. TamableAnimal → TAMEABLE_ANIMAL · Animal/AbstractHorse → PASSIVE_ANIMAL · WaterAnimal → WATER_ANIMAL
7. Enemy-Interface                             → HOSTILE_MOB
8. AbstractGolem → GOLEM · AmbientCreature → AMBIENT · Minecart/Boat → VEHICLE
9. HangingEntity/ArmorStand                    → DECORATION
10. sonst                                      → GENERIC_ENTITY
```

Kategorie → Permission-Kette: `EASY_NPC→interact/attack_easy_npc`, `VILLAGER→trade/interact/attack_villager`, `NPC→…_npc`, alle Tier-Kategorien→`…_animal`, `HOSTILE_MOB→…_mob`, Rest→`…_entity` (jeweils mit Parent-Kette wie oben).

## Easy NPC / Waystones Compatibility

Siehe ANALYSE §9–§12. Kein Compile-/Runtime-Zwang; Erkennung über Registry-Namespace + optionalem Reflection-Interface-Check (Easy NPC) bzw. Block-Tags `#waystones:is_teleport_target` u. a. (Waystones). Beide Provider registrieren sich nur, wenn `FabricLoader.getInstance().isModLoaded(...)` — sonst existieren nur inaktive Codepfade ohne Fremdklassenbezug.

## FTB Chunks / FTB Teams Integration

- **Source of Truth unangetastet**: Claim-Existenz/Owner über `FTBChunksAPI.api().getManager().getChunk(ChunkDimPos)`; Beziehungen über `ChunkTeamData.isTeamMember/isAlly` + `Team.getRankForPlayer`.
- **Interception**: einziges Gameplay-Mixin in FTB-Code = `shouldPreventInteraction` (ANALYSE §16).
- **Team-Defaults = FTB-Teams-Properties** (`EnumProperty` je Permission, Namespace `ftb_granular_claims`): Persistenz, Sync und Team-Settings-GUI liefert FTB Teams nativ. Version-Range-Absicherung in `fabric.mod.json`.

## GUI Integration

- Kontextmenüeintrag in `LargeMapScreen` (Mixin, `@ModifyArg`) + Button im `ChunkScreen` (Mixin) → `RequestChunkPermissionsPacket`.
- Server validiert (geclaimt? Rank ≥ OFFICER oder OP≥2?) und sendet `ChunkPermissionsDataPacket` (Chunk-Overrides, aufgelöste Team-Defaults, Spieler-Overrides mit Namen).
- Client baut FTB-Library-`ConfigGroup` (Untergruppen = Kategorien) → `EditConfigScreen` (identische Optik wie Team-Settings). Anzeige pro Permission: aktueller Wert; bei `DEFAULT` zeigt der Wertetext „Team: <aufgelöster Wert>" → §32-Anforderung (Inherited vs. Override) direkt im Wert sichtbar; Tooltip erklärt Quelle. „Reset to Team Default" = Wert DEFAULT; „Reset all" als eigener Button.
- Spieler-Overrides: eigener FTB-Library-Screen (Liste + Add-per-Name + Remove); pro Spieler `EditConfigScreen` mit Tristate DEFAULT/ALLOW/DENY.
- Änderungen → `UpdateChunkPermissionsPacket`/`UpdatePlayerOverridePacket` → Server **validiert erneut** (Rank, Claim, Permission-Existenz) → `PermissionService` → Storage → Bestätigung.
- Team-Defaults-GUI = FTB Teams „Settings" (nativ, ohne eigenen Code).

## Command Structure (volle Parität, gleiche Service-Schicht)

```
/ftbgc chunk permissions                                  – Übersicht aktueller Chunk
/ftbgc chunk permission get|set|reset <perm> [<access>]
/ftbgc chunk permissions reset
/ftbgc chunk player <player> permissions
/ftbgc chunk player <player> permission set <perm> <allow|deny|default>
/ftbgc chunk player <player> permission reset <perm>
/ftbgc chunk player <player> reset
/ftbgc team permissions
/ftbgc team permission get|set|reset <perm> [<access>]
/ftbgc admin reload | inspect | debug | dump
```

Brigadier-Suggestions: Permission-IDs, Access-Level, Online-Spieler + Spieler mit Overrides. Rechte: Chunk-/Team-Kommandos = Rank ≥ OFFICER des besitzenden Teams oder OP≥2; `admin`-Zweig = OP≥2. GUI und Commands rufen ausschließlich `PermissionService` — keine doppelte Business-Logik.

## Storage Model

`world/ftb_granular_claims/<team-uuid>.json` (GSON, atomarer Write via tmp+move, Speichern bei Mutation + Server-Stop):

```json
{
  "dataVersion": 1,
  "team": "<uuid>",
  "chunks": {
    "minecraft:overworld": {
      "12,-7": {
        "overrides":  { "use_waystone": "public", "attack_easy_npc": "nobody" },
        "players":    { "<uuid>": { "break_block": "allow" } }
      }
    }
  }
}
```

Nur Abweichungen werden gespeichert (DEFAULT ⇒ Eintrag entfällt; leere Objekte werden gelöscht). Team-Defaults liegen **nicht** hier, sondern in FTB-Teams-Properties. `dataVersion` + Migrationshaken vorhanden. Claim-Löschung (`ClaimedChunkEvent.UNCLAIM`) räumt Chunk-Einträge auf.

## Networking

Fabric `CustomPacketPayload` + `PayloadTypeRegistry` (1.21.1) mit `StreamCodec`s:

| Packet | Richtung | Inhalt |
|---|---|---|
| `RequestChunkPermissionsPayload` | C→S | dim, chunkX, chunkZ |
| `ChunkPermissionsDataPayload` | S→C | Editierbarkeit, Chunk-Overrides, aufgelöste Team-Defaults, Spieler-Overrides (uuid+Name) |
| `UpdateChunkPermissionsPayload` | C→S | dim, x, z, Map<perm, AccessLevel> (DEFAULT = löschen) |
| `UpdatePlayerOverridesPayload` | C→S | dim, x, z, targetUuid, Map<perm, OverrideValue> |
| `AddPlayerOverridePayload` | C→S | dim, x, z, Spielername (Server löst UUID auf) |
| `RemovePlayerOverridePayload` | C→S | dim, x, z, targetUuid |

**Alle** Entscheidungen und Validierungen serverseitig; der Client sendet nur Wünsche. Der Server prüft je Paket: Claim vorhanden → besitzendes Team → `TeamRank ≥ OFFICER` des Absenders (oder OP≥2) → Permission-IDs existieren → erst dann Storage-Mutation; Antwort ist stets der frische Serverzustand.

## Mixins, Config, Debug, Cache

- Mixins: siehe ANALYSE §15 (8 Stück, davon 2 Client-GUI).
- Config `config/ftb_granular_claims/groups.json`: Block-Gruppen (`blocks: [ids/#tags] → permission`) und Entity-Gruppen (`entities: [ids/#tags] → interact/attack-Permission`), Default-Datei wird mit dokumentierten Vanilla-+Waystones-Gruppen generiert. JSON statt TOML, weil Fabric keine TOML-Bibliothek mitliefert und GSON garantiert vorhanden ist (inhaltlich 1:1 die gewünschte Struktur).
- Debug: `/ftbgc admin inspect` (Block-/Entity-Inspект per Klick mit Kette, Quelle, Ergebnis), `/ftbgc admin debug` (Log-Spam pro Entscheidung), `/ftbgc admin dump` (alle Permissions, Gruppen, klassifizierte geladene Entity-Typen → Datei).
- Caches: Block→Permission (`IdentityHashMap<Block,…>`), EntityType→Kategorie, Team-Daten lazy-geladen. Invalidierung bei: Datapack-Reload (`ServerLifecycleEvents.END_DATA_PACK_RELOAD`), `/ftbgc admin reload`, `TeamPropertiesChangedEvent`, `ClaimedChunkEvent.*`, Team-Events, Storage-Mutationen. Keine Tick-Arbeit, keine Welt-Scans.
