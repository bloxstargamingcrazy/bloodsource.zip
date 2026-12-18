package dev.bloodprice;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

final class Text {
    private Text() {}

    static Component c(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }

    static void send(CommandSender to, String s) {
        to.sendMessage(c(s));
    }

    static String n(long v) {
        return String.format("%,d", v);
    }
}
