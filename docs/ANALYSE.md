# Phase 1 – Quellcode-Analyse

Alle Aussagen in diesem Dokument wurden direkt aus den echten Quelltexten der folgenden Stände verifiziert:

| Projekt | Stand | Quelle |
|---|---|---|
| FTB Chunks | `v2101.1.21` (Tag) | github.com/FTBTeam/FTB-Chunks |
| FTB Teams | `v2101.1.10` (Tag) | github.com/FTBTeam/FTB-Teams |
| FTB Library | `v2101.1.35` (Tag) | github.com/FTBTeam/FTB-Library |
| Architectury API | Branch `1.21` (13.x, FTB Chunks baut gegen 13.0.8) | github.com/architectury/architectury-api |
| Waystones | Branch `1.21.1` (Version 21.1.41) | github.com/TwelveIterationMods/Waystones |
| Easy NPC | Branch `1.21.1` (Version 7.8.1) | github.com/MarkusBordihn/BOs-Easy-NPC |
| FTB XMod Compat | `v21.1.11` (Tag) | github.com/FTBTeam/FTB-XMod-Compat |

FTB Chunks 2101.1.21 baut laut `gradle.properties` gegen: Minecraft 1.21.1, Fabric Loader 0.16.0, Fabric API 0.102.1+1.21.1, Architectury 13.0.8, FTB Library 2101.1.34, FTB Teams 2101.1.9.

---

## 1. Relevante FTB-Chunks-Klassen

| Klasse | Rolle |
|---|---|
| `dev.ftb.mods.ftbchunks.FTBChunks` | Haupt-Initializer, registriert **alle** Protection-Event-Handler (Architectury-Events) |
| `dev.ftb.mods.ftbchunks.api.Protection` | `@FunctionalInterface`; Konstanten `EDIT_BLOCK`, `INTERACT_BLOCK`, `RIGHT_CLICK_ITEM`, `EDIT_FLUID`, `INTERACT_ENTITY`, `ATTACK_NONLIVING_ENTITY`, `EDIT_AND_INTERACT_BLOCK` (Fabric) |
| `dev.ftb.mods.ftbchunks.api.ProtectionPolicy` | `CHECK` / `DENY` / `ALLOW` |
| `dev.ftb.mods.ftbchunks.api.ClaimedChunkManager` | API-Interface; deklariert `shouldPreventInteraction(...)`, `getChunk(ChunkDimPos)`, `getBypassProtection(UUID)` |
| `dev.ftb.mods.ftbchunks.data.ClaimedChunkManagerImpl` | Implementierung; **zentraler Engpass aller Schutzentscheidungen** |
| `dev.ftb.mods.ftbchunks.api.ChunkTeamData` / `data.ChunkTeamDataImpl` | `canPlayerUse(player, PrivacyProperty)`, `isTeamMember(UUID)`, `isAlly(UUID)` (inkl. `ALLY_MODE`-Weltconfig) |
| `dev.ftb.mods.ftbchunks.api.ClaimedChunk` / `data.ClaimedChunkImpl` | Claim-Daten, `getTeamData()`, `getPos()` |
| `dev.ftb.mods.ftbchunks.api.FTBChunksProperties` | Team-Properties (= FTB-Teams-Properties!): `BLOCK_EDIT_AND_INTERACT_MODE`, `ENTITY_INTERACT_MODE`, `NONLIVING_ENTITY_ATTACK_MODE`, … |
| `dev.ftb.mods.ftbchunks.api.FTBChunksTags` | Whitelist-Tags: `ftbchunks:edit_whitelist`, `ftbchunks:interact_whitelist`, `ftbchunks:right_click_whitelist/blacklist`, `ftbchunks:entity_interact_whitelist`, `ftbchunks:nonliving_entity_attack_whitelist` |
| `dev.ftb.mods.ftbchunks.fabric.FTBChunksExpectedImpl` | Fabric-Plattformcode: liefert die Protection-Objekte für Break/Place/Interact |
| `dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen` | Vollbildkarte; Rechtsklick baut `List<ContextMenuItem>` → `openContextMenu(list)` (Integrationspunkt) |
| `dev.ftb.mods.ftbchunks.client.gui.ChunkScreen` / `ChunkScreenPanel` | Claim-Screen (Linksklick claim, Rechtsklick force-load) |
| `dev.ftb.mods.ftbchunks.FTBCUtils` | `forceHeldItemSync(...)` – Client-Resync nach abgebrochener Aktion via `ClientboundContainerSetSlotPacket(-2, 0, slot, item)` |

## 2. Relevante FTB-Teams-Klassen

| Klasse | Rolle |
|---|---|
| `dev.ftb.mods.ftbteams.api.FTBTeamsAPI` | Einstieg: `FTBTeamsAPI.api().getManager()` |
| `dev.ftb.mods.ftbteams.api.Team` | `getProperty`/`setProperty`, `getRankForPlayer(UUID)`, `getMembers()`, `getExtraData()`+`markDirty()` |
| `dev.ftb.mods.ftbteams.api.TeamRank` | `ENEMY(-100), NONE(0), ALLY(50), INVITED(75), MEMBER(100), OFFICER(500), OWNER(1000)` |
| `dev.ftb.mods.ftbteams.api.property.TeamProperty` + Subtypen | u. a. `EnumProperty` (String-basiert, Typ-ID `ftbteams:enum`) – **von uns genutzt für Team-Defaults** |
| `dev.ftb.mods.ftbteams.api.property.PrivacyMode` | Nur `ALLIES / PRIVATE / PUBLIC` – zu grob für unsere Zwecke (kein OWNER, kein NOBODY) |
| `dev.ftb.mods.ftbteams.api.event.TeamCollectPropertiesEvent` | Registrierung eigener Properties: *„It will appear for display and editing in the team properties GUI"* (Original-Javadoc) |
| `dev.ftb.mods.ftbteams.api.event.TeamPropertiesChangedEvent` | Cache-Invalidierung |
| `dev.ftb.mods.ftbteams.client.gui.MyTeamScreen` | Settings-Button baut `ConfigGroup("ftbteamsconfig")` mit **Untergruppe je Property-Namespace** und öffnet `EditConfigScreen`; speichert via `UpdatePropertiesRequestMessage` |

Lang-Key-Konvention (aus FTB-Chunks-Sprachdatei verifiziert): `ftbteamsconfig.<namespace>` (Gruppentitel), `ftbteamsconfig.<namespace>.<pfad>` (Eintrag), `….tooltip` (Tooltip).

## 3. Wie FTB Chunks Block Protection auf Fabric 1.21.1 durchführt

Eventregistrierung in `FTBChunks.registerEvents()` (Architectury-Events):

```
InteractionEvent.LEFT_CLICK_BLOCK  → blockLeftClick   → shouldPreventInteraction(getBlockBreakProtection())
InteractionEvent.RIGHT_CLICK_BLOCK → blockRightClick  → shouldPreventInteraction(getBlockInteractProtection())
                                                        + bei BlockItem in Hand zusätzlich getBlockPlaceProtection()
InteractionEvent.RIGHT_CLICK_ITEM  → itemRightClick   → shouldPreventInteraction(Protection.RIGHT_CLICK_ITEM)
InteractionEvent.INTERACT_ENTITY   → interactEntity   → shouldPreventInteraction(Protection.INTERACT_ENTITY)
BlockEvent.BREAK                   → blockBreak       → shouldPreventInteraction(getBlockBreakProtection())
BlockEvent.PLACE                   → blockPlace       → shouldPreventInteraction(getBlockPlaceProtection())
PlayerEvent.FILL_BUCKET            → fillBucket       → shouldPreventInteraction(Protection.EDIT_FLUID)
PlayerEvent.ATTACK_ENTITY          → playerAttackEntity → nur NICHT-lebende Entities: ATTACK_NONLIVING_ENTITY
EntityEvent.LIVING_HURT            → onLivingHurt     → nur PvP (Spieler↔Spieler, PvPMode)
InteractionEvent.FARMLAND_TRAMPLE  → farmlandTrample  → shouldPreventInteraction(Protection.EDIT_BLOCK)
```

**Entscheidend:** `FTBChunksExpectedImpl` (Fabric) liefert für **alle drei** Blockpfade dasselbe Objekt:

```java
public static Protection getBlockPlaceProtection()    { return Protection.EDIT_AND_INTERACT_BLOCK; }
public static Protection getBlockInteractProtection() { return Protection.EDIT_AND_INTERACT_BLOCK; }
public static Protection getBlockBreakProtection()    { return Protection.EDIT_AND_INTERACT_BLOCK; }
```

→ Auf Fabric existiert nur die kombinierte Team-Property `ftbchunks:block_edit_and_interact_mode`. Das ist exakt das Ausgangsproblem.

**Der zentrale Engpass** ist `ClaimedChunkManagerImpl.shouldPreventInteraction(Entity actor, InteractionHand hand, BlockPos pos, Protection protection, Entity targetEntity)`:

1. Kein `ServerPlayer` / `DISABLE_PROTECTION` / Admin-Bypass → `false` (erlaubt).
2. Fake-Player-Sonderbehandlung (`ALLOW_FAKE_PLAYERS`).
3. `chunk = getChunk(new ChunkDimPos(level, pos))`; Wildnis (+ kein „no wilderness") → `false`.
4. `policy = protection.getProtectionPolicy(player, pos, hand, chunk, targetEntity)`.
5. `CHECK` → verhindern (außer Spectator); `ALLOW`/`DENY` → direkt.
6. Bei Verhinderung: Chat-Hinweis `ftbchunks.action_prevented` mit Cooldown.

**Jede** FTB-Chunks-Schutzentscheidung läuft durch diese eine Methode. Sie ist damit der perfekte, minimalinvasive Interception-Punkt für unsere Mod (ein einziger Mixin-Injektionspunkt statt Dutzender Event-Races).

Der BlockItem-Workaround steht wörtlich in `FTBChunks.blockRightClick`:

```java
boolean blockItem = sp.getItemInHand(hand).getItem() instanceof BlockItem;
// not ideal since it also prevents right-clicking *any* blocks if holding a block item
//   but necessary - https://github.com/FTBTeam/FTB-Mods-Issues/issues/1752
if (mgr.shouldPreventInteraction(player, hand, pos, FTBChunksExpected.getBlockInteractProtection(), null)
        || blockItem && mgr.shouldPreventInteraction(player, hand, pos, FTBChunksExpected.getBlockPlaceProtection(), null))
```

## 4. Wie echte Blockplatzierung von Interaktion getrennt wird

Auf Fabric sind alle vier Aufrufstellen (LeftClick, RightClick-Interact-Leg, RightClick-Place-Leg, Place-Event) mit **demselben** `Protection`-Objekt unterwegs — das Objekt allein unterscheidet nichts. Die Vanilla-Aufrufpfade unterscheiden aber sauber:

- **Interaktion:** `ServerPlayerGameMode.useItemOn(...)` → Fabric `UseBlockCallback` (dort hängt Architecturys `InteractionEvent.RIGHT_CLICK_BLOCK`, dort ruft FTB beide Legs auf).
- **Platzierung:** `BlockItem.place(BlockPlaceContext)` — Architectury injiziert hier per eigenem Mixin (`dev.architectury.mixin.fabric.MixinBlockItem`) **vor** `placeBlock(...)` und feuert `BlockEvent.PLACE` (cancellable → `InteractionResult.FAIL`). Läuft nur, wenn tatsächlich platziert werden würde.
- **Abbau:** `ServerPlayerGameMode.handleBlockBreakAction(...)` → Fabric `AttackBlockCallback` (Klickbeginn) und `destroyBlock` → Architectury-Mixin `MixinServerPlayerGameMode` feuert `BlockEvent.BREAK` (cancellable).

**Unsere Lösung:** Phase-Tracking über einen serverseitigen Thread-Local-Phasen-Stack (`USE_BLOCK` / `BREAK` / `PLACE`), der auf **zwei Ebenen** gepflegt wird:

1. **Primär auf Paketebene** (`ServerGamePacketListenerImpl.handleUseItemOn` bzw. `handlePlayerAction` für die Destroy-Actions): Der Push sitzt hinter `resetLastActionTime()` mitten im Paket-Handler — also garantiert **bevor** `useItemOn`/`handleBlockBreakAction` überhaupt betreten wird. Damit ist die Phase strukturell (per Kontrollfluss, nicht per Injektionsreihenfolge) gesetzt, wenn Fabric API dort per HEAD-Injection `UseBlockCallback`/`AttackBlockCallback` feuert und FTB Chunks prüft.
2. **Sekundär in `ServerPlayerGameMode.useItemOn`/`handleBlockBreakAction` (HEAD, `priority = 900`)** für Code, der die GameMode-Methoden direkt aufruft (Bot-/Automatisierungs-Mods). Wichtig: Injizieren mehrere Mixins am HEAD derselben Methode, laufen die Callbacks in **Anwendungsreihenfolge** (alle lösen im Prepare-Schritt dieselbe Original-Instruktion auf; jeder Callback landet hinter den zuvor applizierten). Die Anwendungsreihenfolge folgt (Priorität, dann Registrierungsreihenfolge) — und die Registrierungsreihenfolge ist umgebungsabhängig (im Dev-Env lag unser Config vor Fabric API, in Produktions-Modpacks dahinter — dort feuerte FTBs Check vor dem Phase-Push, Phase=NONE, und die granulare Schicht blieb bei jedem Blockklick neutral!). `priority = 900 < 1000` erzwingt: unser Push wird vor Fabric Apis Event-Injection appliziert und läuft damit in jeder Umgebung zuerst.

`BlockItem.place` pusht `PLACE` weiterhin am HEAD (Architectury feuert `BlockEvent.PLACE` mitten in `place` — Reihenfolge dort unkritisch). Unser Interceptor in `shouldPreventInteraction` liest die aktuelle Phase und weiß dadurch exakt, ob der kombinierte `EDIT_AND_INTERACT_BLOCK`-Check gerade eine Interaktion, einen Abbau oder eine echte Platzierung meint. Unbekannte Phase (Aufrufe dritter Mods, z. B. FTB XMod Compats Common-Protection-Provider) → keine Meinung → unverändertes FTB-Verhalten (konservativ). Die Paket-RETURN-Hooks leeren den Stack komplett (Top-Level), wodurch auch Einträge geheilt werden, die durch Cancel-Returns fremder HEAD-Injections (die die RETURN-Pops anderer Mixins überspringen) liegen geblieben sind.

Damit gilt: Waystone-Rechtsklick mit Cobblestone in der Hand = `USE_BLOCK`-Phase → `USE_WAYSTONE`; erst der echte Platzierungsversuch läuft durch `BlockItem.place` → `PLACE`-Phase → `PLACE_BLOCK`.

## 5. Wie Entity Interaction abgefangen wird

`Player.interactOn(...)` → Architectury-Mixin `MixinPlayer` feuert `InteractionEvent.INTERACT_ENTITY` → FTB `interactEntity` → `shouldPreventInteraction(..., Protection.INTERACT_ENTITY, entity)`. Unser Interceptor bekommt die Ziel-Entity als Parameter und verfeinert die Entscheidung (Kategorie → `INTERACT_EASY_NPC`/`INTERACT_VILLAGER`/`INTERACT_ANIMAL`/…).

Fabric feuert `UseEntityCallback` bereits in `ServerGamePacketListenerImpl.handleInteract` — **vor** `Player.interactOn` und damit vor FTB. Diesen früheren Punkt nutzen wir nur für den Inspect-Modus.

## 6. Wie Entity Attacks abgefangen werden

- **Nicht-lebende Entities** (Item Frames, Gemälde, Minecarts): FTB prüft via `PlayerEvent.ATTACK_ENTITY` → `Protection.ATTACK_NONLIVING_ENTITY` → läuft durch `shouldPreventInteraction` → wird von uns verfeinert.
- **Lebende Entities: FTB Chunks schützt sie überhaupt nicht.** `playerAttackEntity` enthält den Kommentar *„intentionally does not prevent attacking living entities"*; `onLivingHurt` behandelt ausschließlich PvP. Angriffe auf Tiere/Villager/NPCs in fremden Claims sind in FTB Chunks 1.21.1 (Fabric) ungeschützt — unsere Mod schließt diese Lücke als zusätzliche Deny-Schicht:
  - `AttackEntityCallback` (Fabric, feuert in `Player.attack`-Pfad vor jedem Schaden): direkte Angriffe.
  - `ServerLivingEntityEvents.ALLOW_DAMAGE` (Fabric API, cancellable): indirekter Schaden, sofern die `DamageSource` einem Spieler zuordenbar ist (Pfeile/Tridents über Owner, Explosionen mit Verursacher, gezähmte Tiere über `OwnableEntity`).

Da FTB lebende Angriffe nie verbietet, gibt es hier keinen „FTB blockiert obwohl wir erlauben"-Konflikt — reine Deny-Schicht genügt.

## 7. Wie Animals erkannt werden

Vanilla-Hierarchie: `Animal extends AgeableMob extends PathfinderMob`; `TamableAnimal extends Animal`; `WaterAnimal extends PathfinderMob`. Es gibt **kein** Vanilla-Entity-Tag `#minecraft:animals` (verifiziert — `EntityTypeTags` enthält kein solches Tag). Unsere Klassifikation nutzt daher: (1) konfigurierbare Entity-Gruppen (IDs + Tags), (2) Klassenhierarchie (`Animal`, `TamableAnimal`, `WaterAnimal`, `AbstractHorse`…), (3) `Enemy`-Interface für Hostiles — in dieser Reihenfolge, mit Cache pro `EntityType`.

## 8. Wie Villager erkannt werden

`Villager extends AbstractVillager implements Npc, ...`; `WanderingTrader extends AbstractVillager`. Beide implementieren das Vanilla-Interface `net.minecraft.world.entity.npc.Npc`. Klassifikation: `AbstractVillager`-Instanz → Kategorie `VILLAGER`. Handel: Der einzige Vanilla-Interaktionspfad eines Villagers ist das Öffnen des Handelsmenüs über `Villager.mobInteract` — „ansprechen" und „handeln" sind in Vanilla derselbe Rechtsklick. Deshalb gilt dokumentiert: Ist `TRADE_VILLAGER` gesetzt (≠ DEFAULT), wird es für den Rechtsklick verwendet, sonst `INTERACT_VILLAGER` (siehe Architektur §Auflösung).

## 9. Wie Easy NPCs tatsächlich registriert sind

- Mod-IDs: **`easy_npc`** (Core, enthält alle Entities), `easy_npc_config_ui` (Editor), `easy_npc_bundle` (Bundle). Konstante: `de.markusbordihn.easynpc.Constants.MOD_ID = "easy_npc"`.
- Registrierung (Fabric): `core/Fabric/.../entity/ModEntityType.java` via `Registry.register(BuiltInRegistries.ENTITY_TYPE, "easy_npc:" + id, ...)`.
- **73 unbedingte Typen** + bis zu 24 bedingte (Epic Fight/Cobblemon/Easy Model Entities), alle im Namespace `easy_npc:`. Beispiele: `easy_npc:humanoid`, `easy_npc:humanoid_slim`, `easy_npc:villager`, `easy_npc:fairy`, `easy_npc:orc`, `easy_npc:iron_golem`, `easy_npc:zombie`, 32 × `*_raw`-Varianten usw.
- Klassenhierarchie: Jede registrierte Klasse erbt von einer generierten `…api.npc.raw.*Raw`-Klasse (je anderes Vanilla-Elternteil: `PathfinderMob`, `Zombie`, `Villager`, `Ghast`, …), und **alle** implementieren `de.markusbordihn.easynpc.entity.easynpc.EasyNPC<E extends Mob>` (das wiederum Vanillas `Npc`-Interface erweitert). Ausnahmen: keine (vollständig geprüft).
- Entity-Tags: Die drei gelieferten Tags (`easy_npc:illagers/skeletons/zombies`) sind **leer** — Tags sind zur Erkennung unbrauchbar.

## 10. Welche Easy-NPC-API verfügbar ist

Es gibt ein dokumentiertes API-Paket `de.markusbordihn.easynpc.api.*` (Actions, Events, Handler; explizit als *experimental* markiert), aber **kein öffentliches Maven-Repository** und kein API-Artefakt. Eine Compile-Time-Dependency ist daher unpraktisch und unnötig. Robusteste Erkennung (vom Easy-NPC-Code selbst so praktiziert für Fremdmod-Erkennung):

1. **Registry-Namespace-Check**: `BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("easy_npc")` — deckt alle 73+ Typen ab, null Kopplung.
2. Ergänzend (nur wenn `easy_npc` geladen): einmalig per `Class.forName("de.markusbordihn.easynpc.entity.easynpc.EasyNPC")` das Interface cachen und `clazz.isInstance(entity)` prüfen — erkennt auch Drittmod-Subklassen der Easy-NPC-API in fremden Namespaces. Kein Compile-Bezug, keine Classloading-Fehler ohne Easy NPC.

## 11. Wie Easy-NPC-Interaktionen technisch ausgelöst werden

Einziger Interaktionspfad (genau **ein** `mobInteract`-Override im gesamten Projekt, Template `NPCRawTemplate.java`):

```java
public InteractionResult mobInteract(Player player, InteractionHand hand) {
    return InteractionHandler.handleMobInteraction(this, player, hand);
}
```

`InteractionHandler.handleMobInteraction`: nur serverseitig + `MAIN_HAND`; nach Item-Sonderfällen (Wand/Preset/Armourer's) feuert es das Action-Event `ON_INTERACTION` (Default-Actions: `OPEN_DEFAULT_DIALOG`, `OPEN_TRADING_SCREEN`) und gibt **immer `InteractionResult.PASS`** zurück. Dialog/Trading öffnen als Seiteneffekt über `MenuManager.getMenuHandler().openDialogMenu(...)` bzw. `TradingDataCapable.openTradingScreen(...)`.

Konsequenzen:
- Unser Gate sitzt **vor** `Player.interactOn` (FTB-Pfad) — wird die Interaktion erlaubt, läuft Easy NPC vollkommen unangetastet weiter (Dialog, Trading, Actions). Wir ersetzen nichts.
- Dialog und Trading laufen durch **dasselbe** Gate (`ON_INTERACTION`); eine zuverlässige Trennung `TALK_TO_NPC` vs. `TRADE_NPC` wäre nur über Eingriffe in Easy-NPC-Interna möglich (verboten per Anforderung §56). Deshalb: `INTERACT_EASY_NPC` umfasst Dialog + Trading + Actions (dokumentiert, analog Villager).
- Angriff: Easy NPCs sind standardmäßig unverwundbar (`CombatAttributes.DEFAULT_IS_INVULNERABLE = true`, `isAttackableByPlayers = false`). `ATTACK_EASY_NPC` greift zusätzlich als Claim-Schutz für NPCs, deren Besitzer sie verwundbar konfiguriert hat.
- Easy NPC enthält **keinerlei** Claim-/Protection-Integration (vollständig geprüft) — keine Konfliktfläche.

## 12. Wie Waystones erkannt werden

- Mod-ID `waystones`, 44 Blöcke. Block-Tags (Datagen, im Jar enthalten):
  - `#waystones:waystones` — **existiert**, enthält nur die 10 Waystone-Varianten.
  - `#waystones:is_teleport_target` — alle 44 interaktiven Blöcke (Waystones, `waystones:warp_plate`, 16 Portstones, 15 Sharestones, `warp_portal`, `fleeting_memorial`). Dieses Tag benutzt Waystones intern selbst (`WaystoneImpl`).
  - `waystones:warp_plate` **existiert** als Block (Teleport dort allerdings via `entityInside`, nicht Rechtsklick).
- Rechtsklick öffnet die Auswahl-GUI **serverseitig** in `WaystoneBlockBase.useWithoutItem` → `Balm.getNetworking().openGui(...)` — d. h. der Klick läuft vorher durch `UseBlockCallback` → FTB → unseren Interceptor. Kein Waystones-Eingriff nötig.
- Erkennung bei uns rein über Block-Tags/IDs in der Default-Gruppenkonfiguration (`#waystones:is_teleport_target` primär) — keine Dependency, keine Classloading-Risiken. Die öffentliche `WaystonesAPI` (Balm-Events wie `WaystoneTeleportEvent.Pre`) existiert, wird aber nicht benötigt.

## 13. Integration in die FTB-Chunks-GUI

Zwei reale Integrationspunkte (beide klein und versionsstabil):

1. **LargeMapScreen-Kontextmenü**: `LargeMapScreen.mousePressed` (Rechtsklick-Zweig) baut lokal `List<ContextMenuItem>` („Add waypoint") und ruft `openContextMenu(list)`. Ein `@ModifyArg`-Mixin auf diesen Aufruf hängt unseren Eintrag **„Granular Permissions"** an, wenn der überfahrene Chunk (aus `regionPanel.blockX/blockZ`, Dimension aus dem Screen) geclaimt ist. → öffnet unsere Chunk-Permission-GUI für genau diesen Chunk.
2. **ChunkScreen-Button**: Mixin auf `ChunkScreen.addWidgets`/`alignWidgets` ergänzt links unter den vorhandenen Buttons (Large Map / Settings / Server Settings) einen Button, der die Chunk-Permission-GUI für den Chunk öffnet, in dem der Spieler steht.

Beide Screens sind FTB-Library-GUIs (`AbstractThreePanelScreen`, `ContextMenuItem`, `SimpleButton`) — unsere eigenen Screens verwenden dieselben FTB-Library-Bausteine (`ConfigGroup` + `EditConfigScreen`) und fühlen sich dadurch nativ an.

## 14. Integration in die FTB-Teams-GUI

Kein einziges GUI-Mixin nötig: `TeamCollectPropertiesEvent.TEAM_PROPS.register(...)` (Architectury-Event von FTB Teams) registriert unsere Team-Default-Properties als `EnumProperty` im Namespace `ftb_granular_claims`. `MyTeamScreen` (Settings-Button) gruppiert Properties **automatisch nach Namespace** in eine eigene Untergruppe im Team-Settings-Dialog und synchronisiert/persistiert sie vollständig über FTB Teams (`UpdatePropertiesRequestMessage`). Titel/Tooltips liefern wir über die Lang-Keys `ftbteamsconfig.ftb_granular_claims[...]`.

## 15. Welche Mixins tatsächlich notwendig sind

| Mixin | Ziel | Zweck |
|---|---|---|
| `ClaimedChunkManagerImplMixin` | `dev.ftb.mods.ftbchunks.data.ClaimedChunkManagerImpl.shouldPreventInteraction` (`@Inject HEAD`, cancellable, `remap=false` für den Methodennamen) | **Der** Interception-Punkt: granulare Entscheidung vor FTBs kombinierter Logik; `PASS` → Original läuft unverändert |
| `ServerPlayerGameModeMixin` | Vanilla `useItemOn` + `handleBlockBreakAction` (HEAD, `priority=900`) | Sekundärer Phasen-Stack `USE_BLOCK` / `BREAK` für Direktaufrufe (Bots/Mods); Priorität < 1000 garantiert Ausführung vor Fabric Apis Event-Injections (siehe §4) |
| `BlockItemMixin` | Vanilla `BlockItem.place` | Phase `PLACE` (echte Platzierung) |
| `ItemEntityMixin` | Vanilla `ItemEntity.playerTouch` | `PICKUP_ITEM` (FTB hat keinen Pfad dafür) |
| `ServerGamePacketListenerImplMixin` | Vanilla `handleUseItemOn` + `handlePlayerAction` | **Primäres** Phasen-Tracking auf Paketebene (`USE_BLOCK`/`BREAK`, injiziert nach `resetLastActionTime`, reihenfolge-immun) + `DROP_ITEM`-Check mit Hotbar-Resync |
| `BasePressurePlateBlockMixin` | Vanilla `entityInside` | `USE_PRESSURE_PLATE` für Spieler |
| `LargeMapScreenMixin` (Client) | FTB Chunks `LargeMapScreen.mousePressed` (`@ModifyArg` auf `openContextMenu`) | Kontextmenüeintrag „Granular Permissions" |
| `ChunkScreenMixin` (Client) | FTB Chunks `ChunkScreen.addWidgets`/`alignWidgets` | Button für Chunk-Permissions |

Alles andere läuft über offizielle Events (Fabric: `AttackEntityCallback`, `ServerLivingEntityEvents.ALLOW_DAMAGE`, `UseEntityCallback` (Inspect), `ServerLifecycleEvents`, `CommandRegistrationCallback`; FTB Teams: `TeamCollectPropertiesEvent`, `TeamPropertiesChangedEvent`, `TeamEvent.*`; FTB Chunks: `ClaimedChunkEvent.*` für Cache-Invalidierung).

## 16. Wie verhindert wird, dass FTB Chunks unsere erlaubte Aktion vorher blockiert

FTB kann eine Aktion **nur** über `shouldPreventInteraction` verhindern (alle Eventhandler delegieren dorthin). Unser Mixin sitzt am Kopf genau dieser Methode:

```
Aktion → Fabric/Architectury-Event → FTB-Handler
       → ClaimedChunkManagerImpl.shouldPreventInteraction
          → [UNSER INTERCEPTOR]
             ALLOW  → return false  (FTB-Logik wird übersprungen → Aktion läuft)
             DENY   → return true   (+ eigene Hinweismeldung)
             PASS   → Original-FTB-Logik unverändert
```

Da die Rückgabe `false` FTBs Eventhandler „nicht verhindern" bedeutet, läuft die Aktion danach ganz normal weiter (Waystone-GUI öffnet, Easy-NPC-Dialog öffnet, …). Wir forken nichts, ersetzen keine FTB-Klassen und duplizieren keine Claim-Daten. Für Aktionen, die FTB gar nicht kennt (Angriffe auf lebende Entities, Item-Pickup/-Drop, Druckplatten), sind wir eine reine Zusatz-Deny-Schicht — dort existiert kein FTB-Veto, das übersteuert werden müsste.

FTB XMod Compat (v21.1.11, Fabric) wurde geprüft: Das Waystones-Modul erzeugt ausschließlich **Karten-Icons** (`WaystoneUpdatedEvent` → Map-Icon) und enthält keinerlei Schutzlogik → keine Konfliktfläche, funktioniert unverändert weiter.

## 17. Risiken für Dupes oder Desync

| Risiko | Behandlung |
|---|---|
| Abgebrochener Rechtsklick mit BlockItem → Client hat Platzierung schon vorhergesagt | Vanilla resynct Block + Nachbarposition nach `handleUseItemOn` ohnehin; zusätzlich Held-Item-Resync wie FTB (`ClientboundContainerSetSlotPacket(-2, 0, slot, stack)`) |
| Abgebrochene Platzierung via `BlockEvent.PLACE`-Cancel | Architectury setzt `InteractionResult.FAIL` **vor** `placeBlock` → Item wird serverseitig nie verbraucht; Held-Item-Resync wie oben |
| Abgebrochener Drop (Q-Taste) | Cancel **vor** `player.drop(...)` in `handlePlayerAction` → Item verlässt das Inventar nie; Hotbar-Resync an Client |
| Abgebrochener Pickup | Cancel am Kopf von `ItemEntity.playerTouch` → Item bleibt unverändert liegen, nichts wurde entnommen |
| Doppelte NPC-Interaktion / doppelte Trades | Gate liegt vor `Player.interactOn`; bei Erlaubnis läuft der Vanilla-/Easy-NPC-Pfad exakt einmal — wir triggern nie selbst eine Interaktion |
| Angriff serverseitig verhindert, Client schwingt trotzdem | identisches Verhalten wie FTB bei Nonliving-Entities: rein visuell, kein Schaden, kein Statuseffekt |
| Geist-Blöcke beim Break-Cancel | `BlockEvent.BREAK`-Cancel läuft vor Zustandsänderung; Vanilla sendet BlockUpdate an den Client |
| Inventar-Desync bei Item-Use-Cancel | Held-Item-Resync (siehe oben), identisch zu FTBs bewährtem Vorgehen |
