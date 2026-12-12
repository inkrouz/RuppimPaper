package io.papermc.paper.enchantments;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Support for custom enchanted books.
 * <p>
 * A custom book is a normal {@link Material#ENCHANTED_BOOK} that can carry:
 * <ul>
 *     <li>vanilla / registry enchantments with <b>any</b> level (the usual max level restriction is ignored),</li>
 *     <li>"virtual" custom enchantments identified only by a {@link NamespacedKey} (for example
 *     {@code ruppim:lifesteal}), stored in the item's persistent data (NBT, {@code PublicBukkitValues}),</li>
 *     <li>arbitrary extra namespaced data tags, and a custom item model.</li>
 * </ul>
 * Virtual enchantments do not need to exist in the enchantment registry, so no datapack is required.
 * <p>
 * Because Bedrock clients (connected through Geyser) cannot read these data tags, the book can additionally
 * render each custom enchantment as plain lore lines. The generated lines are tracked and replaced on refresh, so
 * lore added by other plugins is preserved.
 * <p>
 * Everything is stored under the {@link #NAMESPACE} namespace using only standard persistent data, so books survive
 * restarts and are readable by other plugins.
 */
public final class CustomEnchantBook {

    /**
     * The namespace used for the data tags written by this class.
     */
    public static final String NAMESPACE = "ruppim";

    /**
     * Nested container holding {@code enchantment key -> level} ({@link PersistentDataType#INTEGER}).
     */
    public static final NamespacedKey ENCHANTS_KEY = new NamespacedKey(NAMESPACE, "custom_enchants");
    /**
     * Nested container holding {@code enchantment key -> display name} ({@link PersistentDataType#STRING}).
     */
    public static final NamespacedKey NAMES_KEY = new NamespacedKey(NAMESPACE, "custom_enchant_names");
    /**
     * Nested container with extra user supplied string tags.
     */
    public static final NamespacedKey DATA_KEY = new NamespacedKey(NAMESPACE, "custom_book_data");
    /**
     * Number of lore lines at the start of the lore that were generated for the Bedrock display.
     */
    public static final NamespacedKey LORE_LINES_KEY = new NamespacedKey(NAMESPACE, "generated_lore_lines");

    private CustomEnchantBook() {
    }

    /**
     * Creates a new builder.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Checks if the item carries any virtual custom enchantment.
     *
     * @param item the item
     * @return true if at least one virtual custom enchantment is present
     */
    public static boolean hasCustomEnchants(final @Nullable ItemStack item) {
        return !getCustomEnchants(item).isEmpty();
    }

    /**
     * Reads all virtual custom enchantments of an item (not only books).
     *
     * @param item the item
     * @return an ordered, mutable map of enchantment key to level; empty if none
     */
    public static Map<NamespacedKey, Integer> getCustomEnchants(final @Nullable ItemStack item) {
        final Map<NamespacedKey, Integer> result = new LinkedHashMap<>();
        if (item == null || !item.hasItemMeta()) {
            return result;
        }
        final PersistentDataContainer root = item.getItemMeta().getPersistentDataContainer();
        final PersistentDataContainer enchants = root.get(ENCHANTS_KEY, PersistentDataType.TAG_CONTAINER);
        if (enchants == null) {
            return result;
        }
        for (final NamespacedKey key : enchants.getKeys()) {
            final Integer level = enchants.get(key, PersistentDataType.INTEGER);
            if (level != null && level > 0) {
                result.put(key, level);
            }
        }
        return result;
    }

    /**
     * Gets the level of one virtual custom enchantment.
     *
     * @param item        the item
     * @param enchantment the enchantment key
     * @return the level, or 0 if absent
     */
    public static int getCustomEnchantLevel(final @Nullable ItemStack item, final NamespacedKey enchantment) {
        return getCustomEnchants(item).getOrDefault(enchantment, 0);
    }

    /**
     * Reads an extra data tag written with {@link Builder#data(NamespacedKey, String)}.
     *
     * @param item the item
     * @param key  the tag key
     * @return the value or null
     */
    public static @Nullable String getData(final @Nullable ItemStack item, final NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        final PersistentDataContainer data = item.getItemMeta().getPersistentDataContainer().get(DATA_KEY, PersistentDataType.TAG_CONTAINER);
        return data == null ? null : data.get(key, PersistentDataType.STRING);
    }

    /**
     * Sets (or removes when {@code level <= 0}) a virtual custom enchantment on any item.
     * The Bedrock lore is not refreshed, call {@link #refreshLore(ItemStack)} afterwards if needed.
     *
     * @param item        the item to modify in place
     * @param enchantment the enchantment key
     * @param level       the level, no upper limit is enforced
     * @param displayName the plain display name used for lore, or null to use the key's path
     */
    public static void setCustomEnchant(final ItemStack item, final NamespacedKey enchantment, final int level, final @Nullable String displayName) {
        item.editMeta(meta -> writeEnchant(meta, enchantment, level, displayName));
    }

    /**
     * Merges the virtual custom enchantments of a book into a target item, like an anvil would.
     * <ul>
     *     <li>the higher level wins,</li>
     *     <li>equal levels are upgraded by one, capped by {@code maxLevel},</li>
     *     <li>vanilla enchantments of the book are applied to the target ignoring the level cap.</li>
     * </ul>
     * Plugins should call this from {@code PrepareAnvilEvent} to make custom books work in anvils.
     *
     * @param target   the item that receives enchantments (not modified)
     * @param book     the custom book (not modified)
     * @param maxLevel provides the max level for each virtual enchantment
     * @return a new combined item, never the same instance as {@code target}
     */
    public static ItemStack combine(final ItemStack target, final ItemStack book, final ToIntFunction<NamespacedKey> maxLevel) {
        final ItemStack result = target.clone();
        final Map<NamespacedKey, Integer> have = getCustomEnchants(result);
        final Map<NamespacedKey, String> names = readNames(book);

        for (final Map.Entry<NamespacedKey, Integer> entry : getCustomEnchants(book).entrySet()) {
            final int existing = have.getOrDefault(entry.getKey(), 0);
            final int incoming = entry.getValue();
            final int cap = Math.max(1, maxLevel.applyAsInt(entry.getKey()));
            final int merged;
            if (existing == incoming) {
                merged = Math.min(cap, existing + 1);
            } else {
                merged = Math.min(cap, Math.max(existing, incoming));
            }
            setCustomEnchant(result, entry.getKey(), merged, names.get(entry.getKey()));
        }

        if (book.hasItemMeta() && book.getItemMeta() instanceof final EnchantmentStorageMeta storage) {
            for (final Map.Entry<Enchantment, Integer> entry : storage.getStoredEnchants().entrySet()) {
                final int existing = result.getEnchantmentLevel(entry.getKey());
                if (entry.getValue() > existing) {
                    result.addUnsafeEnchantment(entry.getKey(), entry.getValue());
                }
            }
        }

        refreshLore(result);
        return result;
    }

    /**
     * Rewrites the generated custom enchantment lore lines (shown to Bedrock players and to Java players without
     * advanced tooltips). Lines added by other plugins are kept.
     *
     * @param item the item to update in place
     */
    public static void refreshLore(final ItemStack item) {
        final Map<NamespacedKey, Integer> enchants = getCustomEnchants(item);
        final Map<NamespacedKey, String> names = readNames(item);
        item.editMeta(meta -> {
            final PersistentDataContainer pdc = meta.getPersistentDataContainer();
            final List<Component> existingLore = meta.lore();
            final List<Component> lore = existingLore == null ? new ArrayList<>() : new ArrayList<>(existingLore);

            final int previous = Math.min(pdc.getOrDefault(LORE_LINES_KEY, PersistentDataType.INTEGER, 0), lore.size());
            lore.subList(0, previous).clear();

            final List<Component> generated = new ArrayList<>();
            for (final Map.Entry<NamespacedKey, Integer> entry : enchants.entrySet()) {
                generated.add(formatLine(names.getOrDefault(entry.getKey(), entry.getKey().getKey()), entry.getValue()));
            }
            lore.addAll(0, generated);

            if (generated.isEmpty()) {
                pdc.remove(LORE_LINES_KEY);
            } else {
                pdc.set(LORE_LINES_KEY, PersistentDataType.INTEGER, generated.size());
            }
            meta.lore(lore.isEmpty() ? null : lore);
        });
    }

    /**
     * Formats a single lore line, for example {@code Lifesteal III}.
     *
     * @param name  the plain name
     * @param level the level
     * @return the component, non italic and gray
     */
    public static Component formatLine(final String name, final int level) {
        return Component.text(name + " " + roman(level), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    private static String roman(final int number) {
        if (number <= 0 || number > 3999) {
            return Integer.toString(number);
        }
        final int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        final String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        final StringBuilder builder = new StringBuilder();
        int rest = number;
        for (int i = 0; i < values.length; i++) {
            while (rest >= values[i]) {
                builder.append(symbols[i]);
                rest -= values[i];
            }
        }
        return builder.toString();
    }

    private static Map<NamespacedKey, String> readNames(final @Nullable ItemStack item) {
        final Map<NamespacedKey, String> result = new LinkedHashMap<>();
        if (item == null || !item.hasItemMeta()) {
            return result;
        }
        final PersistentDataContainer names = item.getItemMeta().getPersistentDataContainer().get(NAMES_KEY, PersistentDataType.TAG_CONTAINER);
        if (names == null) {
            return result;
        }
        for (final NamespacedKey key : names.getKeys()) {
            final String name = names.get(key, PersistentDataType.STRING);
            if (name != null) {
                result.put(key, name);
            }
        }
        return result;
    }

    private static void writeEnchant(final ItemMeta meta, final NamespacedKey enchantment, final int level, final @Nullable String displayName) {
        final PersistentDataContainer root = meta.getPersistentDataContainer();
        PersistentDataContainer enchants = root.get(ENCHANTS_KEY, PersistentDataType.TAG_CONTAINER);
        PersistentDataContainer names = root.get(NAMES_KEY, PersistentDataType.TAG_CONTAINER);
        if (enchants == null) {
            enchants = root.getAdapterContext().newPersistentDataContainer();
        }
        if (names == null) {
            names = root.getAdapterContext().newPersistentDataContainer();
        }

        if (level <= 0) {
            enchants.remove(enchantment);
            names.remove(enchantment);
        } else {
            enchants.set(enchantment, PersistentDataType.INTEGER, level);
            if (displayName != null) {
                names.set(enchantment, PersistentDataType.STRING, displayName);
            }
        }

        // nested containers are copies, they have to be written back
        if (enchants.getKeys().isEmpty()) {
            root.remove(ENCHANTS_KEY);
        } else {
            root.set(ENCHANTS_KEY, PersistentDataType.TAG_CONTAINER, enchants);
        }
        if (names.getKeys().isEmpty()) {
            root.remove(NAMES_KEY);
        } else {
            root.set(NAMES_KEY, PersistentDataType.TAG_CONTAINER, names);
        }
    }

    /**
     * Builder for custom enchanted books.
     */
    public static final class Builder {

        private final Map<Enchantment, Integer> registryEnchants = new LinkedHashMap<>();
        private final Map<NamespacedKey, Integer> customEnchants = new LinkedHashMap<>();
        private final Map<NamespacedKey, String> customNames = new LinkedHashMap<>();
        private final Map<NamespacedKey, String> data = new LinkedHashMap<>();
        private @Nullable Component name;
        private @Nullable NamespacedKey itemModel;
        private @Nullable Boolean glint = Boolean.TRUE;
        private boolean bedrockLore = true;
        private int amount = 1;

        @ApiStatus.Internal
        private Builder() {
        }

        /**
         * Adds a registry enchantment, ignoring its max level and the usual restrictions.
         *
         * @param enchantment the enchantment
         * @param level       the level (at least 1)
         * @return this builder
         */
        public Builder enchant(final Enchantment enchantment, final int level) {
            if (level < 1) {
                throw new IllegalArgumentException("level must be at least 1");
            }
            this.registryEnchants.put(enchantment, level);
            return this;
        }

        /**
         * Adds a virtual custom enchantment identified by its own namespaced key.
         *
         * @param key         the enchantment key, e.g. {@code ruppim:lifesteal}
         * @param level       the level (at least 1), no upper limit
         * @param displayName plain display name used in the lore
         * @return this builder
         */
        public Builder customEnchant(final NamespacedKey key, final int level, final String displayName) {
            if (level < 1) {
                throw new IllegalArgumentException("level must be at least 1");
            }
            this.customEnchants.put(key, level);
            this.customNames.put(key, displayName);
            return this;
        }

        /**
         * Adds a virtual custom enchantment, the display name is derived from the key path.
         *
         * @param key   the enchantment key
         * @param level the level (at least 1)
         * @return this builder
         */
        public Builder customEnchant(final NamespacedKey key, final int level) {
            return this.customEnchant(key, level, key.getKey());
        }

        /**
         * Stores an extra namespaced string tag in the item's NBT.
         *
         * @param key   the tag key
         * @param value the value
         * @return this builder
         */
        public Builder data(final NamespacedKey key, final String value) {
            this.data.put(key, value);
            return this;
        }

        /**
         * Sets the item name.
         *
         * @param name the name, null to keep the default
         * @return this builder
         */
        public Builder name(final @Nullable Component name) {
            this.name = name;
            return this;
        }

        /**
         * Sets a custom item model (also what Geyser custom item mappings can key on).
         *
         * @param itemModel the model key, null for the default book
         * @return this builder
         */
        public Builder itemModel(final @Nullable NamespacedKey itemModel) {
            this.itemModel = itemModel;
            return this;
        }

        /**
         * Overrides the enchantment glint, enabled by default so books with only virtual enchantments still glow.
         *
         * @param glint true/false to force, null for vanilla behaviour
         * @return this builder
         */
        public Builder glint(final @Nullable Boolean glint) {
            this.glint = glint;
            return this;
        }

        /**
         * Whether lore lines should be generated for the custom enchantments (default true). Needed for Bedrock
         * players, since they cannot see item data tags.
         *
         * @param bedrockLore true to generate lore
         * @return this builder
         */
        public Builder bedrockLore(final boolean bedrockLore) {
            this.bedrockLore = bedrockLore;
            return this;
        }

        /**
         * Sets the stack size of the resulting item.
         *
         * @param amount the amount
         * @return this builder
         */
        public Builder amount(final int amount) {
            this.amount = amount;
            return this;
        }

        /**
         * Builds the book.
         *
         * @return a new enchanted book item
         */
        public ItemStack build() {
            final ItemStack item = new ItemStack(Material.ENCHANTED_BOOK, this.amount);

            item.editMeta(EnchantmentStorageMeta.class, meta -> {
                for (final Map.Entry<Enchantment, Integer> entry : this.registryEnchants.entrySet()) {
                    meta.addStoredEnchant(entry.getKey(), entry.getValue(), true);
                }
                if (this.name != null) {
                    meta.itemName(this.name);
                }
                if (this.itemModel != null) {
                    meta.setItemModel(this.itemModel);
                }
                if (this.glint != null) {
                    meta.setEnchantmentGlintOverride(this.glint);
                }
                for (final Map.Entry<NamespacedKey, Integer> entry : this.customEnchants.entrySet()) {
                    writeEnchant(meta, entry.getKey(), entry.getValue(), this.customNames.get(entry.getKey()));
                }
                if (!this.data.isEmpty()) {
                    final PersistentDataContainer root = meta.getPersistentDataContainer();
                    final PersistentDataContainer extra = root.getAdapterContext().newPersistentDataContainer();
                    for (final Map.Entry<NamespacedKey, String> entry : this.data.entrySet()) {
                        extra.set(entry.getKey(), PersistentDataType.STRING, entry.getValue());
                    }
                    root.set(DATA_KEY, PersistentDataType.TAG_CONTAINER, extra);
                }
            });

            if (this.bedrockLore) {
                refreshLore(item);
            }
            return item;
        }
    }
}
