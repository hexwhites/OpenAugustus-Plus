package net.augustus.discord.profile;

import lombok.*;
import net.augustus.discord.Discord;

import java.util.Locale;

@Getter
@AllArgsConstructor
@RequiredArgsConstructor
public class Profile {
    String name;
    String inGameName;
    String address;

    public Profile(String name) {
        this.name = name;
    }

    public String getFormatedUserName(boolean colorCode) {
        if (!colorCode) {
            return "§7[" + name + "§7]§r";
        }

        String color = "§f";

        for (String s : Discord.ownerList) {
            if (name.toLowerCase().equals(s)) {
                color = "§c";
                break;
            }
        }
        
        return "§7[" + color + name + "§7]§r";
    }
}
