package net.augustus.discord.profile;

import lombok.*;

@Getter
@AllArgsConstructor
@RequiredArgsConstructor
public class Profile {
    String name;
    String inGameName;
    String address;

    Role role = Role.USER;

    public Profile(String name) {
        this.name = name;
    }

    public Profile(String name, Role role) {
        this.name = name;
        this.role = role;
    }

    public String getFormatedUserName() {
        return "§7[§f" + name + "§7]§r " + role.getFormattedRoleName();
    }
}
