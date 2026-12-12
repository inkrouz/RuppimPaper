package su.ruppim.anvil;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.logging.Level;

/**
 * Связь наковальни ядра с плагином RuppimEnchantsPaper (книги /rupbook).
 * Правила чаров (уровни, предметы, цена) берутся из самого плагина через reflection,
 * потому что ядро не видит его классы при сборке.
 */
final class PluginCharms {
    private static final String PLUGIN = "RuppimEnchantsPaper";

    private PluginCharms() {
    }

    private static Plugin plugin() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(PLUGIN);
        return plugin != null && plugin.isEnabled() ? plugin : null;
    }

    private static Object call(Object target, String name, ItemStack... args) throws ReflectiveOperationException {
        Class<?>[] types = new Class<?>[args.length];
        java.util.Arrays.fill(types, ItemStack.class);
        Method method = target.getClass().getMethod(name, types);
        return method.invoke(target, (Object[]) args);
    }

    private static Object manager(Plugin plugin) throws ReflectiveOperationException {
        return plugin.getClass().getMethod("manager").invoke(plugin);
    }

    /** На книге есть кастомные чары плагина. */
    static boolean hasCustom(ItemStack book) {
        Plugin plugin = plugin();
        if (plugin == null) return false;
        try {
            return !((Map<?, ?>) call(manager(plugin), "read", book)).isEmpty();
        } catch (ReflectiveOperationException e) {
            return fail(e);
        }
    }

    /** Книга плагина: кастомный чар или ванильный выше обычного максимума. */
    static boolean isSpecial(ItemStack book) {
        Plugin plugin = plugin();
        if (plugin == null) return false;
        try {
            return (Boolean) call(manager(plugin), "isSpecialBook", book);
        } catch (ReflectiveOperationException e) {
            return fail(e);
        }
    }

    static Recipes.Result combine(ItemStack first, ItemStack book) {
        Plugin plugin = plugin();
        if (plugin == null) return null;
        try {
            Object result = call(manager(plugin), "combine", first, book);
            if (result == null) return null;
            ItemStack item = (ItemStack) component(result, "item");
            int cost = (Integer) component(result, "cost");
            int limit = plugin.getConfig().getInt("anvil.max-cost", 39);
            return new Recipes.Result(item, Math.max(1, cost), 1, 1, limit);
        } catch (ReflectiveOperationException e) {
            fail(e);
            return null;
        }
    }

    private static Object component(Object record, String name) throws ReflectiveOperationException {
        Method method = record.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(record);
    }

    private static boolean fail(ReflectiveOperationException e) {
        Bukkit.getLogger().log(Level.WARNING, "[RuppimAnvil] Не удалось обратиться к " + PLUGIN, e);
        return false;
    }
}
