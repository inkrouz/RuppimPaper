package su.ruppim.command;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Короткие команды: /gm 1, /gmc, /day, /heal и другие. */
public final class Shortcuts {

    public interface Registrar {
        void register(String name, String description, String usage, String permission, CommandExecutor executor);
    }

    private Shortcuts() {
    }

    public static void register(Registrar registrar) {
        registrar.register("gm", "Сменить режим игры", "/gm <0|1|2|3> [ник]", "ruppim.command.gm",
                (sender, command, label, args) -> {
                    if (args.length < 1 || args.length > 2) return false;
                    GameMode mode = mode(args[0]);
                    return mode != null && setMode(sender, mode, args, 1);
                });
        mode(registrar, "gms", GameMode.SURVIVAL);
        mode(registrar, "gmc", GameMode.CREATIVE);
        mode(registrar, "gma", GameMode.ADVENTURE);
        mode(registrar, "gmsp", GameMode.SPECTATOR);

        time(registrar, "day", "Поставить день", 1000);
        time(registrar, "night", "Поставить ночь", 13000);
        weather(registrar, "sun", "Ясная погода", false);
        weather(registrar, "rain", "Дождь", true);

        registrar.register("heal", "Вылечить", "/heal [ник]", "ruppim.command.heal", (sender, command, label, args) -> {
            Player target = target(sender, args, 0);
            if (target == null) return args.length <= 1;
            var max = target.getAttribute(Attribute.MAX_HEALTH);
            if (max != null && !target.isDead()) target.setHealth(max.getValue());
            target.setFireTicks(0);
            sender.sendMessage("§aИгрок " + target.getName() + " вылечен.");
            return true;
        });
        registrar.register("feed", "Накормить", "/feed [ник]", "ruppim.command.feed", (sender, command, label, args) -> {
            Player target = target(sender, args, 0);
            if (target == null) return args.length <= 1;
            target.setFoodLevel(20);
            target.setSaturation(20);
            sender.sendMessage("§aИгрок " + target.getName() + " накормлен.");
            return true;
        });
        registrar.register("fly", "Включить или выключить полёт", "/fly [ник]", "ruppim.command.fly", (sender, command, label, args) -> {
            Player target = target(sender, args, 0);
            if (target == null) return args.length <= 1;
            boolean fly = !target.getAllowFlight();
            target.setAllowFlight(fly);
            if (!fly) target.setFlying(false);
            sender.sendMessage("§aПолёт игрока " + target.getName() + (fly ? " включён." : " выключен."));
            return true;
        });
    }

    private static void mode(Registrar registrar, String name, GameMode mode) {
        registrar.register(name, "Режим игры", "/" + name + " [ник]", "ruppim.command.gm",
                (sender, command, label, args) -> args.length <= 1 && setMode(sender, mode, args, 0));
    }

    private static GameMode mode(String value) {
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "0", "s", "survival" -> GameMode.SURVIVAL;
            case "1", "c", "creative" -> GameMode.CREATIVE;
            case "2", "a", "adventure" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
    }

    private static boolean setMode(CommandSender sender, GameMode mode, String[] args, int index) {
        Player target = target(sender, args, index);
        if (target == null) return true;
        target.setGameMode(mode);
        String name = switch (mode) {
            case SURVIVAL -> "выживание";
            case CREATIVE -> "креатив";
            case ADVENTURE -> "приключение";
            case SPECTATOR -> "наблюдатель";
        };
        sender.sendMessage("§aРежим игрока " + target.getName() + ": " + name + ".");
        return true;
    }

    /** Игрок из аргумента или сам отправитель; null с сообщением, если не найден. */
    private static Player target(CommandSender sender, String[] args, int index) {
        if (args.length > index + 1) return null;
        if (args.length == index + 1) {
            Player player = Bukkit.getPlayerExact(args[index]);
            if (player == null) sender.sendMessage("§cИгрок не найден.");
            return player;
        }
        if (sender instanceof Player player) return player;
        sender.sendMessage("§cИз консоли укажи ник игрока.");
        return null;
    }

    private static void time(Registrar registrar, String name, String description, long time) {
        registrar.register(name, description, "/" + name, "ruppim.command.time", (sender, command, label, args) -> {
            var world = sender instanceof Player player ? player.getWorld() : Bukkit.getWorlds().get(0);
            world.setTime(time);
            sender.sendMessage("§a" + description + ": готово.");
            return true;
        });
    }

    private static void weather(Registrar registrar, String name, String description, boolean storm) {
        registrar.register(name, description, "/" + name, "ruppim.command.weather", (sender, command, label, args) -> {
            var world = sender instanceof Player player ? player.getWorld() : Bukkit.getWorlds().get(0);
            world.setStorm(storm);
            world.setThundering(false);
            sender.sendMessage("§a" + description + ": готово.");
            return true;
        });
    }
}
