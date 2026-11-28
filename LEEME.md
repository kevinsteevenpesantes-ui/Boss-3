# Sombra Voraz + Guardian Oscuro (mini boss) + esbirros — Fabric 1.21.4

Copia la carpeta `src/` encima de la de tu repo (reemplaza los archivos con el mismo nombre).
Paquete: `com.example.bossmod` — mod id: `bossmod`.

## Java (`src/main/java/com/example/bossmod/`)
- BossMod.java, BossModClient.java    registro de entidades, huevos y renderers (YA registra las capas de los modelos, no hay que editar nada a mano)
- BossEntity.java                      Sombra Voraz (3 fases, ataques, esbirros)
- BossModel.java, BossRenderer.java, BossRenderState.java
- MiniBossEntity.java                  Guardian Oscuro (Warden con 800 de vida y 45 de dano)
- MiniBossModel.java, MiniBossRenderer.java, MiniBossRenderState.java
- MinionEntity.java, MinionRenderer.java   esqueletos oscuro / consumido / fantasma

## Texturas (`src/main/resources/assets/bossmod/textures/entity/`)
- boss.png (64x128), mini_boss_oscuro.png (256x128), esqueleto_fantasma.png (64x32)
- OJO: tambien hacen falta `esqueleto_oscuro.png` y `esqueleto_consumido.png` en esa carpeta
  (no venian en los zips; si ya los tienes en tu repo, no hagas nada).

## Invocar
/summon bossmod:boss
/summon bossmod:mini_boss_oscuro
(o con sus huevos en la pestana de huevos generadores)
