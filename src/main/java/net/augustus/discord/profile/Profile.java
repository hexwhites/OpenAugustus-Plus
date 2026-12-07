package net.augustus.discord.profile;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import net.augustus.discord.Discord;

import java.util.Locale;

@Getter
@AllArgsConstructor
public class Profile {
    String name;
    String inGameName;

    public String getFormatedUserName() {
        String color = "§f";

        for (String s : Discord.ownerList) {
            if (name.toLowerCase().equals(s)) {
                color = "§c";
                break;
            }
        }
        
        return "§7[" + color + name + "§7]§r ";
    }
}
