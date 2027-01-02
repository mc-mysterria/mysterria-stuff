package net.mysterria.stuff.domain.joinmessage.model;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class JoinMessageDraft {
    private final List<MessagePair> pairs = new ArrayList<>();
    private String sound;
}
