# Настройки под низкий CPU / RAM / диск

Сначала сделай бэкап. Меняй только эти строки в своих файлах, не заменяй файлы целиком.
В скобках указано, чем платишь.

## server.properties
```
view-distance=8                    # меньше дальность прорисовки
simulation-distance=5              # дальние фермы не работают
network-compression-threshold=256
sync-chunk-writes=false            # при отключении питания можно потерять последние записи
```

## bukkit.yml
```yaml
spawn-limits:          # меньше мобов
  monsters: 40
  animals: 8
  water-animals: 3
  water-ambient: 8
  ambient: 1
ticks-per:
  monster-spawns: 4
```

## spigot.yml (world-settings.default)
```yaml
entity-activation-range:   # дальние мобы «спят»
  animals: 16
  monsters: 24
  misc: 8
merge-radius:
  item: 3.5
  exp: 4.0
mob-spawn-range: 4
```

## config/paper-world-defaults.yml
```yaml
chunks:
  max-auto-save-chunks-per-tick: 8   # ровнее нагрузка на диск
  delay-chunk-unloads-by: 5s         # меньше RAM
  prevent-moving-into-unloaded-chunks: true
environment:
  optimize-explosions: true
collisions:
  max-entity-collisions: 2           # ломает некоторые мобофермы
misc:
  redstone-implementation: ALTERNATE_CURRENT   # редкие схемы ведут себя иначе
  update-pathfinding-on-block-update: false    # мобы чуть медленнее перестраивают путь
```

## Диск
- Поставь границу мира: `/worldborder set 10000`. Это главное против роста мира.
- Раз в неделю удаляй старые `logs/*.log.gz`: `find logs -name '*.log.gz' -mtime +7 -delete`

## Geyser (config.yml)
```yaml
gameplay:
  max-visible-custom-skulls: 32
  custom-skull-render-distance: 24
advanced:
  cache-images: 7          # скины на диске не дольше 7 дней
  bedrock:
    compression-level: 4   # меньше CPU, чуть больше трафика
```
