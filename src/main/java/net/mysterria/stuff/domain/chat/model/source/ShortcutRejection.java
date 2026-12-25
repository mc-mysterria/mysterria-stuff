package net.mysterria.stuff.domain.chat.model.source;

import net.kyori.adventure.text.Component;
import net.mysterria.stuff.domain.chat.model.ParsedShortcut;

public enum ShortcutRejection {

    MISSING_ARGUMENTS {
        @Override
        public Component describe(ParsedShortcut parsed) {
            return Component.text("Add your message: !" + parsed.getTypedAlias() + " "
                    + parsed.getShortcut().getArgumentHint());
        }
    },

    UNSUPPORTED_CHARACTERS {
        @Override
        public Component describe(ParsedShortcut parsed) {
            return Component.text("!" + parsed.getTypedAlias()
                    + " was not sent: the message contains unsupported characters.");
        }
    };

    public abstract Component describe(ParsedShortcut parsed);
}
