package net.mysterria.stuff.domain.chat.model;

import lombok.Data;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;

import java.util.Set;

@Data
public class ChatSettings {

    public static final int FULL_WIDTH = 320;
    public static final ChatSettings DEFAULT = new ChatSettings(Set.of(), FULL_WIDTH);

    private final Set<ChatTab> muted;
    // the client never says how wide its chat window is
    private final int width;
}
