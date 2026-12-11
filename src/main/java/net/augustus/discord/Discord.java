package net.augustus.discord;

import lombok.Getter;
import net.augustus.Augustus;
import net.augustus.discord.profile.Profile;
import net.augustus.modules.misc.IRC;
import net.augustus.utils.ChatUtil;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.hooks.EventListener;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class Discord extends ListenerAdapter implements EventListener {

    @Getter
    private final static Discord instance = new Discord();

    private JDA jda;

    private MessageChannel IRC_CHAT_CHANNEL, IRC_SERVER_CHANNEL, OWNER_LIST_CHANNEL;

    private long serverMessageID = -1;

    public static boolean connected = false;

    private long lastSend = 0;

    public static List<String> ownerList = new CopyOnWriteArrayList<>();

    public void init() {
        connected = false;

        try {
            String token = new DiscordConnector("wh1te::L0uF::n3ur0n_n0_sl33p")
                .unmix("AlxWb2MkREYdAngTGHglQyUKYS4ZbQMsEChgLU0FB25zFgJqJ1YUAhlQCzQ3HUQhQjxKIyYvdD1FcgR0CwsxfX1vUCtHZDw6");

            jda = JDABuilder.createDefault(token)
                .enableIntents(GatewayIntent.MESSAGE_CONTENT)
                .setEnableShutdownHook(false)
                .addEventListeners(this)
                .build();

            long start = System.currentTimeMillis();
            while (jda.getStatus() != JDA.Status.CONNECTED) {
                if (System.currentTimeMillis() - start > 5000) {
                    throw new IllegalStateException("Таймаут подключения (5 сек)");
                }
            }

            for (MessageChannel channel : jda.getGuilds().get(0).getTextChannels()) {
                String name = channel.getName();

                if (name.equals("irc-server")) {
                    IRC_SERVER_CHANNEL = channel;
                }

                if (name.equals("irc-chat")) {
                    IRC_CHAT_CHANNEL = channel;
                }

                if (name.equals("owner-list")) {
                    OWNER_LIST_CHANNEL = channel;
                }
            }

            connected = true;
            ownerList = checkOwners();
        } catch (Throwable e) {
            connected = false;

            if (jda != null) {
                jda.shutdownNow();
                jda = null;
            }
        }
    }

    public void stop() {
        try {
            deleteServerMessage();
        } catch (Throwable ignored) {
        }

        JDA current = jda;
        jda = null;
        if (current != null) {
            try {
                current.shutdown();
            } catch (Throwable ignored) {
            }
        }

        connected = false;
    }

    private void errorProcess(Throwable throwable) {
        if (throwable instanceof ErrorResponseException) {
            ErrorResponseException response = (ErrorResponseException) throwable;
            if (response.getErrorResponse() == ErrorResponse.UNKNOWN_MESSAGE) {
                serverMessageID = -1;
            }
        }
    }

    private void messageProcess(Message message) {
        serverMessageID = message.getIdLong();
    }

    public void sendServerMessage(String inGameName, String address) {
        if (!connected) return;
        String message = getName() + "~" + inGameName + "~" + address;

        if (serverMessageID != -1) {
            IRC_SERVER_CHANNEL.editMessageById(serverMessageID, message).queue(msg -> {}, err -> {
                this.errorProcess(err);
                IRC_SERVER_CHANNEL.sendMessage(message).queue(this::messageProcess);
            });
            return;
        }

        IRC_SERVER_CHANNEL.sendMessage(message).queue(this::messageProcess);
    }

    private void deleteServerMessage() {
        if (serverMessageID == -1 || !connected)
            return;

        IRC_SERVER_CHANNEL.deleteMessageById(serverMessageID).queue(n -> serverMessageID = -1, this::errorProcess);
    }

    public void sendIrcMessage(String message) {
        if (!connected) return;

        if (System.currentTimeMillis() - lastSend < 3000) {
            ChatUtil.sendChat("Wait 3 seconds before resending the message.");
            return;
        }

        lastSend = System.currentTimeMillis();

        IRC_CHAT_CHANNEL.sendMessage(getName() + "~" + " " + message).queue();
    }

    public String getName() {
        String discordName = DiscordRpcManager.discordUsername;
        String windowsName = System.getProperty("user.name");

        return discordName.equals("") ? windowsName : discordName;
    }

    public List<Profile> checkUsers() {
        List<Profile> profiles = new CopyOnWriteArrayList<>();

        if (connected) {
            for (Message message : IRC_SERVER_CHANNEL.getIterableHistory()) {
                String msg = message.getContentRaw();

                String[] args = msg.split("~");

                if (args.length >= 2) {
                    String name = args[0];
                    String inGameName = args[1];
                    String address = "null";

                    if (args.length > 2) {
                        address = args[2];
                    }

                    profiles.add(new Profile(name, inGameName, address));
                }
            }
        }

        return profiles;
    }

    public List<String> checkOwners() {
        List<String> owners = new CopyOnWriteArrayList<>();

        if (connected) {
            for (Message message : OWNER_LIST_CHANNEL.getIterableHistory()) {
                owners.add(message.getContentRaw());
            }
        }

        return owners;
    }

    @Override
    public void onMessageReceived(@NonNull MessageReceivedEvent event) {
        if (Augustus.getInstance().starting)
            return;

        IRC irc = Augustus.getInstance().getModuleManager().irc;

        if (!irc.isToggled() || !irc.ircChat.getValue())
            return;

        MessageChannel channel = event.getChannel();

        if (channel == IRC_CHAT_CHANNEL) {
            String[] args = event.getMessage().getContentRaw().split("~");

            if (event.getMessage().getContentRaw().contains("§")) {
                return;
            }

            if (args.length == 2) {
                String name = args[0];
                String message = args[1];

                Profile profile = new Profile(name);

                ChatUtil.printRawChat("§6[§9IRC-Chat§6] " + profile.getFormatedUserName(true) + message);
            }
        }
    }
}