package net.mysterria.stuff.config.models;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class JoinSound {
    private String id;
    private String name;
    private String key;
    private float volume;
    private float pitch;
}
