package net.mysterria.stuff.domain.chat.service;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.papermc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.Component;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.MinecraftServer;
import net.mysterria.stuff.domain.chat.model.LineWrap;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

// chat lines put together from parts encoded once: encoding the tab bar again for every line cost 300 microseconds each
public class ChatBytes {

    // a row the client finds a pixel too long would be broken again and its rest would hang there without a bar
    private static final int SPARE_WIDTH = 3;
    private static final int PACKET_ID = packetId();

    public static byte[] of(Component text) {
        return of(PaperAdventure.asVanilla(text));
    }

    // broken here and not by the client, so that every row can carry the tab bar
    public static List<byte[]> rows(Component line, int chatWidth) {
        LineWrap wrap = new LineWrap(chatWidth - SPARE_WIDTH);
        StringBuilder text = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        PaperAdventure.asVanilla(line).visitWithoutResult((style, part) -> {
            wrap.add(part, style.isBold());
            text.append(part);
            styles.addAll(Collections.nCopies(part.length(), style));
            return Optional.empty();
        }, Style.EMPTY);
        List<Integer> starts = wrap.getStarts();
        if (starts.size() == 1) {
            return List.of(of(line));
        }
        List<byte[]> rows = new ArrayList<>();
        for (int row = 0; row < starts.size(); row++) {
            int from = starts.get(row);
            int to = row + 1 == starts.size() ? text.length() : starts.get(row + 1);
            if (row + 1 < starts.size() && Character.isWhitespace(text.charAt(to - 1))) {
                to--;
            }
            MutableComponent piece = net.minecraft.network.chat.Component.literal(row == 0 || text.charAt(from - 1) == '\n' ? "" : " ");
            for (int end = from; from < to; from = end) {
                while (end < to && styles.get(end) == styles.get(from)) {
                    end++;
                }
                piece.append(net.minecraft.network.chat.Component.literal(text.substring(from, end)).setStyle(styles.get(from)));
            }
            rows.add(of(piece));
        }
        return rows;
    }

    private static byte[] of(net.minecraft.network.chat.Component text) {
        Tag tag = ComponentSerialization.CODEC.encodeStart(registries().createSerializationContext(NbtOps.INSTANCE), text).getOrThrow();
        CompoundTag whole = new CompoundTag();
        if (tag instanceof CompoundTag compound) {
            whole = compound;
        } else {
            whole.put("text", tag);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            whole.write(new DataOutputStream(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    // {text: "", extra: [parts]} as a system chat packet
    public static ByteBuf packet(List<byte[]> parts) {
        ByteBuf packet = Unpooled.buffer(64 + parts.stream().mapToInt(part -> part.length).sum());
        VarInt.write(packet, PACKET_ID);
        packet.writeByte(Tag.TAG_COMPOUND);
        name(packet, Tag.TAG_STRING, "text").writeShort(0);
        name(packet, Tag.TAG_LIST, "extra").writeByte(Tag.TAG_COMPOUND).writeInt(parts.size());
        parts.forEach(packet::writeBytes);
        return packet.writeByte(Tag.TAG_END).writeBoolean(false);
    }

    private static ByteBuf name(ByteBuf packet, int type, String name) {
        packet.writeByte(type).writeShort(name.length()).writeCharSequence(name, StandardCharsets.US_ASCII);
        return packet;
    }

    private static int packetId() {
        ByteBuf sample = Unpooled.buffer();
        GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(registries())).codec()
                .encode(sample, new ClientboundSystemChatPacket(net.minecraft.network.chat.Component.empty(), false));
        return VarInt.read(sample);
    }

    private static RegistryAccess registries() {
        return MinecraftServer.getServer().registryAccess();
    }
}
