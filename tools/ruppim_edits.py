#!/usr/bin/env python3
"""Ruppim edits applied on top of the applied vanilla sources (run after ./gradlew applyPatches).
Idempotent: an edit whose result is already present is skipped; a missing anchor fails the build."""
import sys
R = "paper-server/src/minecraft/java/net/minecraft/"
M = 1000  # max enchantment level

EDITS = [
    # ---- enchantment level limit: 255 -> 1000
    ("world/item/enchantment/ItemEnchantments.java", "Codec.intRange(1, 255)", f"Codec.intRange(1, {M})", 1),
    ("world/item/enchantment/ItemEnchantments.java", "level < 0 || level > 255", f"level < 0 || level > {M}", 1),
    ("world/item/enchantment/ItemEnchantments.java", "Math.min(level, 255)", f"Math.min(level, {M})", 2),
    ("world/item/enchantment/Enchantment.java", "public static final int MAX_LEVEL = 255;", f"public static final int MAX_LEVEL = {M}; // Ruppim - was 255", 1),
    ("world/item/enchantment/Enchantment.java", 'ExtraCodecs.intRange(1, 255).fieldOf("max_level")', f'ExtraCodecs.intRange(1, {M}).fieldOf("max_level")', 1),
    ("server/commands/EnchantCommand.java",
     "if (level > enchantment.getMaxLevel()) {\n            throw ERROR_LEVEL_TOO_HIGH.create(level, enchantment.getMaxLevel());",
     "if (level > Enchantment.MAX_LEVEL) { // Ruppim - no per-enchantment level limit\n            throw ERROR_LEVEL_TOO_HIGH.create(level, Enchantment.MAX_LEVEL);", 1),
    ("world/inventory/AnvilMenu.java",
     "if (level > enchantment.getMaxLevel() && !this.bypassEnchantmentLevelRestriction) { // Paper - bypass anvil level restrictions\n                                level = enchantment.getMaxLevel();",
     "if (level > Enchantment.MAX_LEVEL && !this.bypassEnchantmentLevelRestriction) { // Paper - bypass anvil level restrictions; Ruppim - cap is MAX_LEVEL, not the enchantment's own max\n                                level = Enchantment.MAX_LEVEL;", 1),
    ("world/inventory/AnvilMenu.java", "public int maximumRepairCost = 40;", 'public int maximumRepairCost = Integer.MAX_VALUE; // Ruppim - no "Too Expensive!"', 1),
    # ---- no death messages (players and pets)
    ("server/level/ServerPlayer.java",
     "boolean showDeathMessage = this.level().getGameRules().get(GameRules.SHOW_DEATH_MESSAGES);",
     "boolean showDeathMessage = false; // Ruppim - death messages are disabled", 1),
    ("world/entity/TamableAnimal.java",
     "serverLevel.getGameRules().get(GameRules.SHOW_DEATH_MESSAGES)",
     "false /* Ruppim - death messages are disabled */", 1),
    # ---- advancements: "*" disables everything except recipe unlocking
    ("server/ServerAdvancementManager.java",
     'org.spigotmc.SpigotConfig.disabledAdvancements.contains("*")',
     '(org.spigotmc.SpigotConfig.disabledAdvancements.contains("*") && !id.getPath().startsWith("recipes/"))', 1),
]

bad = 0
for rel, old, new, count in EDITS:
    path = R + rel
    s = open(path, encoding="utf-8").read()
    if s.count(old) == count:
        open(path, "w", encoding="utf-8").write(s.replace(old, new))
        print("OK     ", rel, "|", old[:60].replace("\n", " "))
    elif s.count(new) >= 1:
        print("SKIP   ", rel, "(already applied)")
    else:
        print("MISSING", rel, "|", old[:80].replace("\n", " "), f"(found {s.count(old)}, want {count})")
        bad += 1
sys.exit(1 if bad else 0)
