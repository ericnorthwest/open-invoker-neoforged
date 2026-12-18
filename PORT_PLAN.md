# План переноса Open Invoker: Forge 1.20.1 → NeoForge 1.21.1

Порядок построен так, чтобы на каждом этапе проект компилировался и запускался.
Сквозные правила для всех файлов:

- `net.minecraftforge.*` → `net.neoforged.neoforge.*` (события), `net.neoforged.fml.*` (загрузка).
- Шина: `IEventBus`/`FMLJavaModLoadingContext` → конструктор `@Mod(IEventBus, ModContainer)`;
  игровые события — `NeoForge.EVENT_BUS.register(...)`, модовые — `modEventBus.addListener(...)`.
- `RegistryObject.get()` → `DeferredHolder.value()` (или `.get()`, но `value()` — канон).
- `DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)` → `@OnlyIn(Dist.CLIENT)` / `FMLEnvironment.dist`.
- `ResourceLocation` в 1.21 создаётся через `ResourceLocation.fromNamespaceAndPath(ns, path)`.

---

## Этап 1. Чистая логика (без Minecraft API) — компилируется сразу

| Файл | Что переписать |
|---|---|
| `Spell.java` | Ничего. Копировать как есть. |
| `Balance.java` | Ничего. |
| `CombatRules.java` | Ничего. |
| `HudLayout.java` | Ничего. |
| `Progression.java` | Ничего. |
| `InvokerState.java` | Только импорты: `CompoundTag` в NeoForge тот же (`net.minecraft.nbt.CompoundTag`). Логика не меняется. |

## Этап 2. Ресурсы и конфигурация

| Файл/артефакт | Что переписать |
|---|---|
| `assets/**`, `sounds.json`, `lang/*.json` | Копировать как есть (формат не менялся). |
| `data/openinvoker/damage_type/arcane.json` | Формат damage type в 1.21 совместим — проверить поля (`message_id` и т.п.). |
| `data/minecraft/tags/damage_type/*.json` | Копировать; проверить, что теги `bypasses_armor`/`bypasses_cooldown` существуют в 1.21 (да). |
| `pack.mcmeta` | `pack_format` → 34 (1.21.1), `forge:` → `neoforge:` в description при желании. |
| `META-INF/mods.toml` | Удалить — в NeoForge используется шаблон `src/main/templates/META-INF/neoforge.mods.toml` (уже есть). Перенести description/авторов туда. |
| `InvokerConfig.java` | `ForgeConfigSpec` → `ModConfigSpec` (`net.neoforged.neoforge.common.ModConfigSpec`). Регистрация: не через `ModLoadingContext`, а `modContainer.registerConfig(ModConfig.Type.COMMON, InvokerConfig.SPEC)`. Доступ к значениям: `DAMAGE.get()` → `DAMAGE.get().doubleValue()`. |

## Этап 3. Registrations (общее ядро)

| Файл | Что переписать |
|---|---|
| `InvokerSounds.java` | `DeferredRegister<SoundEvent>` → `DeferredRegister.Items`/`DeferredRegister.SOUND_EVENT` из `net.neoforged.neoforge.registries`. `ForgeRegistries.SOUND_EVENTS` → `NeoForgeRegistries.SOUND_EVENTS`. `SoundEvent.createVariableRangeEvent(id)` — в 1.21 конструктор `SoundEvent` принимает `ResourceKey<SoundEvent>`; использовать `new SoundEvent(ResourceKey.create(Registries.SOUND_EVENT, id))` или проверить наличие `createVariableRangeEvent`. |
| `Invoker.java` (главный класс) | Скелет уже есть (`OpenInvokerNeoforged`). Слияние: `DeferredRegister.Items.ITEMS`, `.register(name, Supplier)` → возвращает `DeferredItem<Item>`; `MobEffect` — `DeferredRegister.MOB_EFFECT`; сущности — `DeferredRegister.ENTITY_TYPE`. `ForgeRegistries.*` → `NeoForgeRegistries.*`. `BuildCreativeModeTabContentsEvent` → `net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent` (аналог есть). `MobEffect(MobEffectCategory.HARMFUL, color)` + `addAttributeModifier(..., Operation.MULTIPLY_TOTAL)` — в 1.21 API тот же. `EntityType.Builder.of(...).sized().build("openinvoker:arcane_visual")` — в 1.21 `build(String)` принимает ключ; проверить сигнатуру (`build(String key)` есть). Конфиг регистрировать через `modContainer`. |
| `InvokerItems.java` | Почти без изменений: `Item.Properties().stacksTo(1).rarity(Rarity.EPIC)` — то же. `InteractionResultHolder.sidedSuccess/success/fail` — те же. `p.getCooldowns().addCooldown(this, int)` — тот же. `mob.setNoAi(true)`, `getPersistentData()` — те же. `hasLineOfSight(target)` — в 1.21.1 есть. Проверить `target.stopUsingItem()`. |

## Этап 4. Сеть — самая большая переработка

| Файл | Что переписать |
|---|---|
| `InvokerNetwork.java` | Полностью переписать под payload-систему NeoForge:<br>• `SimpleChannel` → три record'а, реализующих `CustomPacketPayload` (`Request`, `Snapshot`, `HexStatus`) с `TYPE` и `StreamCodec<RegistryFriendlyByteBuf, T>`.<br>• Регистрация в `RegisterPayloadHandlersEvent` (модовая шина): `event.registrar("1")`, `playToClient`/`playToServer` + `DirectionalPayloadHandler` или `registrar.playBidirectional`.<br>• Отправка: `PacketDistributor.sendToServer(payload)`, `sendToPlayer`, `sendToPlayersTrackingEntityAndSelf(entity, payload)` (замена `TRACKING_ENTITY_AND_SELF`).<br>• Ручные encode/decode `FriendlyByteBuf` заменяются `StreamCodec.composite(...)` / `VarInts.CODEC` и т.п.<br>• `DistExecutor` в обработчике Snapshot → `@OnlyIn(Dist.CLIENT)` или проверка `FMLEnvironment.dist`. |

## Этап 5. Серверная логика

| Файл | Что переписать |
|---|---|
| `ArcaneVisual.java` | • `IEntityAdditionalSpawnData` → в NeoForge 1.21: `addAdditionalSpawnData(StreamCodec)` в конструкторе или `IEntityWithComplexSpawn` (`writeSpawnData/readSpawnData(FriendlyByteBuf)`) — выбрать по документации.<br>• `getAddEntityPacket()` → ванильный `Entity#getAddEntityPacket()` (NetworkHooks больше не нужен).<br>• `SynchedEntityData.defineId`, `entityData.get/set` — без изменений.<br>• `shouldBeSaved()` — проверить имя (в 1.20.1 было `isPersisted`/`shouldBeSaved`; в 1.21 — `shouldBeSaved`).<br>• `lerpTo(...)` — сигнатура в 1.20.5+ изменена; переопределить под новую.<br>• `addParticle(ParticleOptions, ...)` — `SimpleParticleType` совместим; проверить аргументы (в 1.21 добавлен `boolean force` в части оверлоадов). |
| `InvokerAttack.java` | • `@EventBusSubscriber` → ручная регистрация в `NeoForge.EVENT_BUS` (или `@Mod.EventBusSubscriber` NeoForge-версии).<br>• `TickEvent.LevelTickEvent`/`Phase` → `net.neoforged.neoforge.event.tick.LevelTickEvent`.<br>• `owner.damageSources().playerAttack(owner)` — в 1.21 `DamageSources#playerAttack` есть; проверить.<br>• `p.swing(InteractionHand.MAIN_HAND, true)` — в 1.21 сигнатура `swing(Hand)` без второго аргумента (проверить).<br>• `target.hurtMarked = true` — поле удалено в 1.20.5+; заменить на `target.syncPosition()` / `setDeltaMovement` (проверить по маппингам).<br>• `ClipContext`, `AABB.inflate`, `getEntitiesOfClass` — без изменений.<br>• `EnderDragonPart`, `dragon.hurt(dragon.head, source, dmg)` — проверить `hurt(DamageSource, float)` у EnderDragon в 1.21. |
| `SpellEngine.java` | • Те же тик-события и шина, что выше.<br>• `BaseFireBlock.canBePlacedAt(level, pos, Direction)` — в 1.21 сигнатура `canBePlacedAt(LevelReader, BlockPos, Direction)`; проверить.<br>• `MobEffects.MOVEMENT_SLOWDOWN`, `MobEffects.WEAKNESS` — те же константы.<br>• `new MobEffectInstance(effect, duration, amp, ambient, visible)` — в 1.21.1 есть (возможно добавился параметр `showIcon`; использовать 5-аргументный).<br>• `EntityType.BLAZE.create(level)` — в 1.21 `create(Level)` есть.<br>• `setSecondsOnFire`, `getPersistentData()`, `MoverType.SELF` — без изменений.<br>• `sendParticles(...)` — проверить оверлоады (в 1.21 `ParticleOptions` + `double speed`).<br>• `SoundEvents.*` — константы те же. |
| `InvokerLogic.java` (самый большой) | • Все события → NeoForge-аналоги:<br>  - `PlayerInteractEvent` (+`EntityInteract`, `EntityInteractSpecific`) → `InteractionEvent` (`net.neoforged.neoforge.event.entity.player.InteractionEvent`); `setCanceled/setCancellationResult` → `setCanceled`/`setUseItem` и т.п. (API interact-событий в NeoForge отличается — свериться).<br>  - `AttackEntityEvent` → `EntityAttackEvent`.<br>  - `LivingAttackEvent` (входящий) и `LivingDamageEvent` (исходный урон) → оба маппятся на `LivingIncomingDamageEvent` (cancellable, `getAmount()/setAmount()`); семантику «после применения» проверить — возможно понадобится `LivingIncomingDamageEvent` + своя пост-обработка.<br>  - `LivingDropsEvent` → в NeoForge 1.21 заменён на `LootTableEvent`/механизм loot modifiers; для «Blaze не дропает стержень» проще всего loot modifier JSON или `LivingLootTableEvent` (проверить доступность).<br>  - `LivingChangeTargetEvent`, `LivingFallEvent`, `PlayerTickEvent`, `LevelTickEvent`, `RegisterCommandsEvent`, `ServerStoppedEvent`, `BlockEvent.BreakEvent`, `LivingEntityUseItemEvent.Start`, `PlayerEvent.*` (Clone/LoggedIn/LoggedOut/Respawn/StartTracking/ChangedDimension), `PlayerXpEvent.XpChange` — есть в NeoForge, правки только импортов.<br>• `DamageSource`: конструктор `new DamageSource(holder, directEntity, causingEntity)` в 1.21.1 существует; holder получать через `level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(key)` (в 1.21 `registryOrThrow` → `lookupOrThrow`). Либо `p.damageSources().magic()`-подобный хелпер.<br>• `server.isPvpAllowed()` — в 1.21 удалено; использовать `level.pvpOverrides()`/gamerule `pvp` (проверить).<br>• `p.canHarmPlayer(other)` — проверить наличие в 1.21.1 (`ServerPlayer#canHarmPlayer` есть).<br>• `addTransientModifier`, `AttributeModifier.Operation.MULTIPLY_TOTAL/ADDITION` — без изменений.<br>• `FakePlayer` → `net.neoforged.neoforge.common.util.FakePlayer` (deprecated, но есть; альтернатива — убрать ветку).<br>• `p.experienceLevel`, `experienceProgress`, `getXpNeededForNextLevel()` — без изменений.<br>• `getInventory().getFreeSlot()`, `containerMenu.broadcastChanges()` — без изменений.<br>• Brigadier-команды — без изменений. |

## Этап 6. Клиент

| Файл | Что переписать |
|---|---|
| `HexRenderer.java` | • События: `RenderLivingEvent.Pre` → `net.neoforged.neoforge.client.event.RenderLivingEvent.Pre`; `ClientTickEvent` → neoforge tick-пакет; `ClientPlayerNetworkEvent.LoggingOut` — есть.<br>• `EntityType.PIG.create(mc.level)` — проверить (в 1.21 `create(Level)`).<br>• Остальная логика (копия позы свиньи) — без изменений. |
| `InvokerModel.java` | • `ModelPart.render(PoseStack, MultiBufferSource, ...)` → в 1.21 сигнатура `render(PoseStack, VertexConsumer, int packedLight, float r, float g, float b, float a)`; буфер брать `buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE))` один раз.<br>• `LayerDefinition.create(mesh, 64, 64).bakeRoot()` — без изменений.<br>• `ItemDisplayContext`, `getItemInHandRenderer().renderItem(...)` — сигнатуру `renderItem` проверить (в 1.21.1 аргументы те же). |
| `ArcaneRenderer.java` | • `EntityRenderer` + `EntityRendererProvider.Context` — те же; поле `shadowRadius` — есть.<br>• `RenderType.lightning()`, `entityTranslucent(ResourceLocation)` — есть.<br>• `VertexConsumer.vertex(...).color(...).uv(...).overlayCoords(...).uv2(...).normal(...).endVertex()` — в 1.21.1 цепочка та же (проверить порядок/наличие `uv2`).<br>• `shouldRender(ArcaneVisual, Frustum, double, double, double)` — сигнатура в 1.21: `shouldRender(T, Frustum, double, double, double)` — проверить (в 1.20.5+ было изменение). |
| `InvokerClient.java` | • События: `RegisterKeyMappingsEvent`, `RegisterGuiOverlaysEvent`, `RenderHandEvent`, `RenderPlayerEvent.Pre`, `InputEvent.InteractionKeyMappingTriggered`, `ScreenEvent.Init.Post`, `ScreenEvent.Render.Pre`, `ClientTickEvent`, `ClientPlayerNetworkEvent.LoggingOut` — всё есть в NeoForge, правки импортов.<br>• `KeyMapping`: в NeoForge 1.21 конструктор `(String name, String categoryId, InputConstants.Type, int code)`; `KeyConflictContext` сохранён NeoForge — проверить актуальный конструктор.<br>• `GuiGraphics.blit(ResourceLocation, x, y, u, v, w, h, texW, texH)` — в 1.21 есть оверлоад без `blit`-смещения; проверить.<br>• `mc.options.hideGui` — в 1.21 переименовано в `hideGui`/`guiScale`? Проверить (`Options#hideGui` есть).<br>• `Screen.hasAltDown()` — есть.<br>• `e.setSwingHand(false)` у `InteractionKeyMappingTriggered` — проверить наличие в NeoForge-версии события. |
| `InvokerScreen.java` | • `renderBackground(GuiGraphics)` — есть.<br>• `g.renderTooltip(font, Component, mouseX, mouseY)` — в 1.21.1 сигнатура `renderTooltip(Font, List<Component>, int, int)` или новый оверлоад с `Component`; проверить.<br>• `Button.builder(...).bounds(...).build()`, `addRenderableWidget` — без изменений.<br>• `isPauseScreen()` — есть. |

## Этап 7. Сборка и проверка

1. `./gradlew build` — компиляция.
2. `./gradlew runClient` — запуск, проверка:
   - регистрация предметов/эффекта/сущности/звуков;
   - `/openinvoker help`, выдача essence, трансформация;
   - каст всех 10 заклинаний, визуалы, hex (свинья), refresher;
   - HUD, экран, клавиши;
   - сеть: join/leave, sync при tracking.
3. `./gradlew runServer` — серверная часть, логи на NPE.

---

## Сводный порядок работ

1. Этап 1 (чистая логика) → компилируется.
2. Ресурсы + `InvokerConfig` + `pack.mcmeta`.
3. `InvokerSounds` → `Invoker` (регистрации) → `InvokerItems`.
4. `InvokerNetwork` (payload-система) — самый трудоёмкий файл.
5. `ArcaneVisual` → `InvokerAttack` → `SpellEngine` → `InvokerLogic`.
6. Клиент: `HexRenderer` → `InvokerModel` → `ArcaneRenderer` → `InvokerClient` → `InvokerScreen`.
7. Сборка, runClient/runServer, отладка.

Ориентировочная трудоёмкость: этапы 1–3 — быстро; этап 4 (сеть) и `InvokerLogic` — основная работа; клиент — средняя.