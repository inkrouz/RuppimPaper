#!/bin/bash
S=$(find paper-server/src -type d -path "*net/minecraft" | head -1)/../..
echo "SRC=$S"; S=$(cd $S && pwd)
g(){ echo; echo "### $1  ::  $2"; grep -n -E "$2" "$S/$1" | head -${3:-30}; }
g net/minecraft/world/item/enchantment/ItemEnchantments.java "255|clamp|Math.min|Mth"
g net/minecraft/world/item/enchantment/Enchantment.java "intRange|255|getMaxLevel|maxLevel" 20
g net/minecraft/world/item/enchantment/EnchantmentHelper.java "255|clamp"
g net/minecraft/world/inventory/AnvilMenu.java "getMaxLevel|40|TOO_EXPENSIVE|maximumRepairCost|canEnchant|creative|hasInfiniteMaterials" 40
g net/minecraft/server/commands/EnchantCommand.java "getMaxLevel|level" 20
g net/minecraft/server/level/ServerPlayer.java "SHOW_DEATH_MESSAGES|showDeathMessage|getCombatTracker\(\).getDeathMessage" 20
g net/minecraft/server/PlayerAdvancements.java "ANNOUNCE_ADVANCEMENTS|announce|broadcast|display" 20
g net/minecraft/world/entity/TamableAnimal.java "SHOW_DEATH_MESSAGES|getDeathMessage" 10
g net/minecraft/server/players/PlayerList.java "broadcastSystemMessage|disconnect" 10
echo; echo "### mc source files"; find "$S" -name "ItemEnchantments.java" -o -name "AnvilMenu.java" | head
