#!/bin/bash
S=$(cd paper-server/src/minecraft/java && pwd)
r(){ echo; echo "### $1 [$2-$3]"; sed -n "$2,$3p" "$S/$1" | cat -A | sed 's/\$$//' | head -80; }
r net/minecraft/world/item/enchantment/ItemEnchantments.java 44 58
r net/minecraft/world/item/enchantment/ItemEnchantments.java 128 148
r net/minecraft/world/inventory/AnvilMenu.java 195 275
r net/minecraft/server/commands/EnchantCommand.java 74 84
echo; echo "### MAX_LEVEL uses"; grep -rn "Enchantment.MAX_LEVEL\|MAX_LEVEL" paper-server/src/minecraft/java paper-server/src/main/java --include=*.java | grep -i enchant | head -20
echo; echo "### craftbukkit enchant limits"; grep -rn "255\|getMaxLevel" paper-server/src/main/java/org/bukkit/craftbukkit/enchantments paper-server/src/main/java/org/bukkit/craftbukkit/inventory/CraftMetaItem.java 2>/dev/null | head -15
