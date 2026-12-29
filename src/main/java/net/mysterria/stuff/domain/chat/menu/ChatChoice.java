package net.mysterria.stuff.domain.chat.menu;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.mysterria.stuff.domain.chat.model.ChatSettings;
import net.mysterria.stuff.domain.chat.model.FeedLine;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public class ChatChoice {

    public static final Key SAVE = Key.key(FeedLine.CLICKS, "save");
    public static final Set<ChatTab> CHOICES = EnumSet.complementOf(EnumSet.of(ChatTab.ALL));
    public static final String QUESTION = "What do you want to see in chat?";
    public static final String RULE = "Anything switched off still waits in its own tab. Private messages and warnings always show.";

    private static final String WIDTH = "width";
    private static final int LEAST_WIDTH = 150;

    public static Dialog dialog(ChatSettings settings) {
        List<DialogInput> inputs = new ArrayList<>();
        CHOICES.forEach(tab -> inputs.add(DialogInput.bool(tab.id(), Component.text(tab.getAbout())).initial(!settings.getMuted().contains(tab)).build()));
        inputs.add(DialogInput.numberRange(WIDTH, Component.text("Your Width in Options, Chat Settings"), LEAST_WIDTH, ChatSettings.FULL_WIDTH)
                .step(1f).initial((float) settings.getWidth()).width(300).build());
        return Dialog.create(dialog -> dialog.empty()
                .base(DialogBase.builder(Component.text(QUESTION))
                        .body(List.of(DialogBody.plainMessage(Component.text(RULE), 300)))
                        .inputs(inputs).build())
                .type(DialogType.confirmation(
                        ActionButton.builder(Component.text("Save")).action(DialogAction.customClick(SAVE, null)).build(),
                        ActionButton.builder(Component.text("Cancel")).build())));
    }

    public static ChatSettings read(DialogResponseView answers) {
        Set<ChatTab> muted = EnumSet.noneOf(ChatTab.class);
        for (ChatTab tab : CHOICES) {
            if (Boolean.FALSE.equals(answers.getBoolean(tab.id()))) {
                muted.add(tab);
            }
        }
        // the answer comes from the client, which may send any number or none
        Float width = answers.getFloat(WIDTH);
        return new ChatSettings(muted, width == null ? ChatSettings.FULL_WIDTH : Math.clamp(width.intValue(), LEAST_WIDTH, ChatSettings.FULL_WIDTH));
    }
}
