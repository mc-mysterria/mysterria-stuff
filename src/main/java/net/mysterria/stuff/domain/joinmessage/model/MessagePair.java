package net.mysterria.stuff.domain.joinmessage.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class MessagePair {
    private String join;
    private String quit;

    public boolean isEmpty() {
        return join == null && quit == null;
    }
}
