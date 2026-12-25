package net.mysterria.stuff.util.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.CommandSender;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class Feedback {

    public static final String LABEL = "Command";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm 'UTC'", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    public static void error(CommandSender sender, String message) {
        ChatKind.WARNING.send(sender, LABEL, Component.text(message));
    }

    public static void success(CommandSender sender, String message) {
        ChatKind.INFO.send(sender, LABEL, Component.text(message, TextColor.color(0x80FF80)));
    }

    public static void info(CommandSender sender, String message) {
        ChatKind.INFO.send(sender, LABEL, Component.text(message));
    }

    public static void field(CommandSender sender, String label, String value) {
        ChatKind.INFO.send(sender, LABEL, Component.text(label + ": ")
                .append(Component.text(value == null ? "(not set)" : value, TextColor.color(0x7EC8E3))));
    }

    public static String date(long millis) {
        return DATE.format(Instant.ofEpochMilli(millis));
    }

    public static void flag(CommandSender sender, String label, boolean value) {
        ChatKind.INFO.send(sender, LABEL, Component.text(label + ": ")
                .append(Component.text(value ? "yes" : "no", TextColor.color(value ? 0x80FF80 : 0xFF8080))));
    }
}
