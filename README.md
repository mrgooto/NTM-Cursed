# NTM Cursed Explosions (1.7.10)

Перенос взрывной системы из **NTM-Cursed-Addon** (1.12.2) на **NTM Space 1.7.10**
(HBM-NTM, форк JameH2). Первая очередь — ядерные, водородные (термоядерные),
бейлфайр и эндотермические взрывы.

## Что перенесено

| Класс (1.7.10) | Оригинал (1.12.2, LGPL) | Что это |
|---|---|---|
| `com.bufka.cursedexplosions.explosion.CursedExplosionNT` | `LCEExplosionNT` (Drillgon200/Leafia/movblock) | Атрибутные взрывы: FIRE / BALEFIRE / DIGAMMA / DIGAMMA_CIRCUIT / LAVA / LAVA_V / ALLMOD / ALLDROP / NODROP / NOPARTICLE / NOSOUND / NOHURT / **DFC_FALL** (блоки не исчезают, а падают вниз, засыпая местность) |
| `com.bufka.cursedexplosions.torex.CursedTorex` | `LCETorex` (Alcater/Leafia/movblock) | Тороидальная симуляция грибовидного облака: конвекция, кольцо, ударная волна, конденсация по влажности биома, 4 типа (обычный / бейлфайр / дигамма / эндотермический), стоп-кадр привязки к расчётному взрыву |
| `com.bufka.cursedexplosions.client.render.CursedTorexRender` | `LCETorexRender` (Alcater/Leafia/movblock) | Рендер: вспышка, столб огня, двухпроходный рендер клаттеров (аддитивное ядро + альфа-дым) |
| `BlockCursedDetonator` | собственный код (по паттерну `NukeTsar`/`NukeMike` из NTM) | Тестовый блок-детонатор |

Механика разрушений (кратер, лучи, радиация) — штатная NTM: `EntityNukeExplosionMK5.statFac(...)`.
Cursed-часть добавляет поверх визуал (Torex) и атрибутные эффекты (ExplosionNT).

## Детонатор (тест)

Поставь блок `cursed_detonator` (вкладка Decorations) и кликни ПКМ:

- **пустая рука** → ядерный (r=50, как NukeMike)
- **порох** → водородный/термоядерный (r=100, как Tsar)
- **светопыль** → бейлфайр (Torex Bale + BALEFIRE-атрибут)
- **снежок** → эндотермический (Torex Endo + DFC_FALL)

## Требования

- Minecraft 1.7.10, Forge 10.13.4.1614
- **HBM-NTM 1.0.27 (NTM Space)** в mods/ — обязателен (`required-after:hbm@[1.0.27,)`)
- Опционально для сборки окружения: Angelica 2.2.55, LWJGL3ify 3.1.1 (GTNH nexus)

## Сборка

Проект настроен на GTNH convention plugin (`com.gtnewhorizons.gtnhconvention`,
Gradle 9.7.1 + Jabel, Java 21 → байткод Java 8):

```bash
./gradlew build
```

NTM jar положен в `libs/` (compileOnly). Проверенная альтернативная сборка без
Gradle-сетапа (использовалась для артефакта в этом репозитории):

```bash
# scripts/cursedbuild/gen_stubs.sh    — 60 стабов MC/FML/LWJGL (MCP-имена)
# scripts/cursedbuild/build.sh        — javac --release 8 против стабов + libs/*.jar
# scripts/cursedbuild/gen_mcp2srg.py  — MCP→SRG маппинг из forge userdev (packaged.srg + CSV)
# SpecialSource --srg-in mcp2srg.srg  — ремап релизного jar в SRG-имена (FML 1.7.10 runtime)
```

Готовый jar: `cursedexplosions-1.0.0.jar` (SRG-имена, для релизной игры).

## Лицензии

- `CursedExplosionNT`, `CursedTorex`, `CursedTorexRender` — порт LGPL-3.0-only кода
  из `modules/lgpl-code` репозитория NTM-Cursed-Addon. Авторские права:
  Drillgon200, Alcater, Leafia, movblock, xlzv (см. SPDX-заголовки в файлах).
  Исходники LICENSE / LICENSE.LESSER: https://github.com/ntmleafia/NTM-Cursed-Addon
- **НЕ перенесено** (PolyForm Shield 1.0.0 запрещает порты на другие версии
  как конкурирующие продукты): `NukeLCA`, миксины `MixinExplosionNuke*`,
  FLEIA-эффекты (`folkvangr`), DebugBoomBlock.

## Отличия порта от 1.12.2-оригинала

Только платформенное API: `BlockPos`→`ChunkPosition`, `IBlockState`→`Block`+meta,
`DataParameter/DataManager`→`DataWatcher` (id 25/26), строковые частицы/звук,
`worldObj.lastLightningBolt` (поле), switch-стрелки→классический switch (Java 8),
`removeIf`→ручной цикл.
Логика симуляции (клаттеры, конвекция, цвета, тайминги) — без изменений.

## Спавн/синхронизация Torex (важно)

В 1.12.2-оригинале `LCETorex` спавнился через `world.weatherEffects` + **ручные
кастомные пакеты** (`TorexPacket`/`TorexFinishPacket`). В порте это заменено на
эталонный NTM-паттерн (`EntityNukeTorex.statFac`):

```java
world.spawnEntityInWorld(torex);           // обычный трекинг FML
TrackerUtil.setTrackingRange(world, torex, 1000);  // видимость с большого расстояния
// DataWatcher (scale, type) синхронизируется автоматически
```

Это потребовало:
- `EntityRegistry.registerModEntity(CursedTorex.class, ...)` в `preInit` —
  иначе `spawnEntityInWorld` не запускает трекинг и клиент ничего не видит;
- `@SidedProxy` + `RenderingRegistry.registerEntityRenderingHandler(CursedTorex.class, new CursedTorexRender())`
  в `ClientProxy.init` — иначе существо спавнится, но не рисуется;
- `DataWatcher` для `scale`/`type` вместо `EntityDataManager` — синхронизация
  через штатный трекинг, без ручных пакетов.

Именно отсутствие этих двух регистраций в первой сборке было причиной того,
что «мод ничего не делал»: torex спавнился на сервере, но пакет уходил в
чужой канал NTM (`PacketDispatcher.wrapper` не знал о моих классах), и рендер
не был зарегистрирован → клиент не получал и не рисовал гриб.

