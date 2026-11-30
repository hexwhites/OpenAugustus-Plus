package net.augustus.events.listeners;


import net.augustus.events.EventChat;
import net.augustus.events.EventManager;
public interface ChatListener {
   EventChat CHAT_EVENT = new EventChat();

   void onChat(EventChat event);

   static EventChat onChat2(String str) {
      // Fresh event per message: a shared instance gets reset by nested or off-thread sends mid-dispatch.
      EventChat event = new EventChat();
      EventChat.reset(event, str);
      EventManager.getEventBus().post(5, event);
      return event;
   }
}
