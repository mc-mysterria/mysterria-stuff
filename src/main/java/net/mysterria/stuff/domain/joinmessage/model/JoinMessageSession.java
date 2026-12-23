package net.mysterria.stuff.domain.joinmessage.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import net.mysterria.stuff.domain.joinmessage.model.source.SessionStep;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@RequiredArgsConstructor
public class JoinMessageSession {
    private final boolean free;
    private final List<MessagePair> pairs = new ArrayList<>();
    private SessionStep step = SessionStep.AWAITING_JOIN;
    private String joinMessage;
    private String sound;
}
