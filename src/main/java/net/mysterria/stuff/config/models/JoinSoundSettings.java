package net.mysterria.stuff.config.models;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class JoinSoundSettings {
    private int cooldownMinutes;
    private List<JoinSound> sounds;
}
