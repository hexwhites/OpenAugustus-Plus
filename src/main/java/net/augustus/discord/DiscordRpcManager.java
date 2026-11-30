package net.augustus.discord;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import net.augustus.Augustus;
import net.arikia.dev.drpc.DiscordEventHandlers;
import net.arikia.dev.drpc.DiscordRPC;
import net.arikia.dev.drpc.DiscordRichPresence;
import net.arikia.dev.drpc.DiscordUser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenAddServer;
import net.minecraft.client.gui.GuiScreenServerList;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.Util;

public class DiscordRpcManager {
   public static String discordUserTag = "";
   private final long startTimestamp = System.currentTimeMillis();
   private boolean running;
   private boolean connected;
   private String presence;
   private long nextDiscordCheck;
   private long shutdownTime;
   // The native library keeps raw pointers to these JNA callbacks, so they must stay reachable for the whole session.
   private final DiscordEventHandlers handlers = new DiscordEventHandlers.Builder()
      .setReadyEventHandler(this::onReady)
      .setErroredEventHandler((code, message) -> System.err.println("Discord RPC error " + code + ": " + message))
      .setDisconnectedEventHandler((code, message) -> {
         this.connected = false;
         System.err.println("Discord RPC disconnected " + code + ": " + message);
      })
      .build();

   private void onReady(DiscordUser discordUser) {
      this.connected = true;
      System.out.println("Discord RPC connected");
      if (discordUser != null) {
         discordUserTag = discordUser.userId + "###" + discordUser.username;
      }
   }

   public void onTick() {
      if (Augustus.getInstance().getModuleManager().noDiscordRPC.isToggled()) {
         if (this.presence != null) {
            // Discord can keep the activity after the pipe closes (it is bound to our pid), so clear it first
            // and give the native IO thread (wakes within 500 ms) time to send that before shutting down.
            this.presence = null;
            this.shutdownTime = System.currentTimeMillis() + 1000L;
            DiscordRPC.discordClearPresence();
         } else if (System.currentTimeMillis() >= this.shutdownTime) {
            this.shutdown();
         }

         return;
      }

      if (!DiscordRPC.isAvailable()) {
         return;
      }

      // discord-rpc retries with a growing backoff (up to 60 s) that also delays reading Discord's handshake reply
      // once it is back, and Shutdown/Initialize do not reset it. So only keep a session while Discord's IPC endpoint exists.
      long now = System.currentTimeMillis();
      if (!this.connected && now >= this.nextDiscordCheck) {
         this.nextDiscordCheck = now + 1000L;
         if (!isDiscordRunning()) {
            this.shutdown();
         } else if (!this.running) {
            this.running = true;
            DiscordRPC.discordInitialize("1576550356048023753", this.handlers, false);
         }
      }

      if (!this.running) {
         return;
      }

      Minecraft mc = Minecraft.getMinecraft();
      if (mc.theWorld == null) {
         GuiScreen screen = mc.currentScreen;
         boolean multiplayerMenu = screen instanceof GuiMultiplayer
            || screen instanceof GuiScreenServerList
            || screen instanceof GuiScreenAddServer
            || screen instanceof GuiConnecting
            || screen instanceof GuiDisconnected;
         this.updatePresence("Idle", multiplayerMenu ? "Multiplayer Menu" : "Main Menu");
      } else if (mc.isSingleplayer()) {
         this.updatePresence("Playing lonely in singleplayer", "Ingame");
      } else {
         // Joins that bypass the server list (e.g. --server) have no ServerData, so fall back to the live connection.
         ServerData serverData = mc.getCurrentServerData();
         SocketAddress address = mc.getNetHandler() != null ? mc.getNetHandler().getNetworkManager().getRemoteAddress() : null;
         String ip = serverData != null ? serverData.serverIP : address instanceof InetSocketAddress ? ((InetSocketAddress)address).getHostString() : "a server";
         this.updatePresence("Maybe cheating on " + ip, "Cheating");
      }

      DiscordRPC.discordRunCallbacks();
   }

   // The native library queues the presence until Discord is connected and resends it after every reconnect,
   // so it only has to be pushed when it changes.
   private void updatePresence(String details, String state) {
      String presence = details + '\n' + state;
      if (presence.equals(this.presence)) {
         return;
      }

      this.presence = presence;
      DiscordRPC.discordUpdatePresence(
         new DiscordRichPresence.Builder(state).setDetails(details).setBigImage("logo", "").setStartTimestamps(this.startTimestamp).build()
      );
   }

   // Same endpoints discord-rpc connects to: \\?\pipe\discord-ipc-N on Windows, <temp dir>/discord-ipc-N elsewhere.
   private static boolean isDiscordRunning() {
      if (Util.getOSType() == Util.EnumOS.WINDOWS) {
         String[] pipes = new File("\\\\.\\pipe\\").list();
         if (pipes == null) {
            return true;
         }

         for (String pipe : pipes) {
            if (pipe.startsWith("discord-ipc-")) {
               return true;
            }
         }

         return false;
      }

      String dir = System.getenv("XDG_RUNTIME_DIR");
      dir = dir != null ? dir : System.getenv("TMPDIR");
      dir = dir != null ? dir : System.getenv("TMP");
      dir = dir != null ? dir : System.getenv("TEMP");
      dir = dir != null ? dir : "/tmp";
      for (int i = 0; i < 10; i++) {
         if (new File(dir, "discord-ipc-" + i).exists()) {
            return true;
         }
      }

      return false;
   }

   public void shutdown() {
      if (this.running) {
         this.running = false;
         this.connected = false;
         this.presence = null;
         DiscordRPC.discordShutdown();
      }
   }
}
