package net.augustus.discord;

import lombok.Getter;
import net.augustus.discord.profile.Profile;
import net.augustus.utils.ChatUtil;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.EventListener;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static net.augustus.utils.interfaces.MC.mc;

public class Discord extends ListenerAdapter implements EventListener {

    @Getter
    private final static Discord instance = new Discord();

    private JDA jda;

    private MessageChannel IRC_CHAT_CHANNEL, IRC_SERVER_CHANNEL;

    private long serverMessageID = -1;

    public static boolean connected = false;

    private long lastSend = 0;

    public static String[] ownerList = new String[] {
        "deathlksr", "hexwhite", "kai"
    };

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
            }

            connected = true;
        } catch (Throwable e) {
            connected = false;

            if (jda != null) {
                jda.shutdownNow();
                jda = null;
            }
        }
    }

    public void stop() {
        deleteServerMessage();
        jda.shutdown();
    }

    public void trySendServerMessage(String inGameName) {
        if (!connected) return;
        sendServerMessage(inGameName);
    }

    private void sendServerMessage(String inGameName) {
        String message = getIrcName() + ":" + inGameName;

        if (serverMessageID != -1) {
            IRC_SERVER_CHANNEL.editMessageById(serverMessageID, message).queue();
        } else {
            IRC_SERVER_CHANNEL.sendMessage(message).queue(msg -> serverMessageID = msg.getIdLong());
        }
    }

    private void deleteServerMessage() {
        if (serverMessageID == -1 || !connected)
            return;

        IRC_SERVER_CHANNEL.deleteMessageById(serverMessageID).queue(n -> serverMessageID = -1);
    }

    public void sendIrcMessage(String message) {
        if (!connected) return;

        if (System.currentTimeMillis() - lastSend < 3000) {
            ChatUtil.sendChat("Wait 3 seconds before resending the message.");
            return;
        }

        lastSend = System.currentTimeMillis();

        Profile profile = new Profile(getIrcName(), mc.getSession().getUsername());

        IRC_CHAT_CHANNEL.sendMessage(profile.getFormatedUserName() + "~" + message).queue();
    }

    public String getIrcName() {
        String discordName = DiscordRpcManager.discordUsername;
        String windowsName = System.getProperty("user.home");

        return discordName.equals("") ? windowsName : discordName;
    }

    public List<Profile> checkUsers() {
        if (!connected)
            return new CopyOnWriteArrayList<>();

        List<Profile> profiles = new CopyOnWriteArrayList<>();

        for (Message message : IRC_SERVER_CHANNEL.getIterableHistory()) {
            String msg = message.getContentRaw();

            String[] args = msg.split(":");

            if (args.length == 2) {
                String name = args[0];
                String inGameName = args[1];

                profiles.add(new Profile(name, inGameName));
            }
        }

        return profiles;
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        MessageChannel channel = event.getChannel();

        if (channel == IRC_CHAT_CHANNEL) {
            String[] args = event.getMessage().getContentRaw().split("~");

            if (args.length == 2) {
                String name = args[0];
                String message = args[1];

                ChatUtil.printRawChat(name + message);
            }
        }
    }
}