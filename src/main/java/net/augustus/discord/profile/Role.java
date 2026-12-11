package net.augustus.discord.profile;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum Role {

    USER("User", "§9"),
    MEDIA("Media", "§c"),
    OWNER("Owner", "§4");

    private final String name;
    private final String colorPrefix;

    public String getFormattedRoleName() {
        return "§7[" + colorPrefix + name + "§7]§r";
    }
}
