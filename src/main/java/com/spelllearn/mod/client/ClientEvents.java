package com.spelllearn.mod.client;

import com.mojang.blaze3d.platform.InputConstants.Type;
import com.spelllearn.mod.client.listening.ListeningMode;
import com.spelllearn.mod.learning.client.LearningClient;
import com.spelllearn.mod.learning.client.LearningCommands;
import com.spelllearn.mod.voice.Voice;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.player.Input;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent.Chat;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.client.event.InputEvent.MouseScrollingEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderLivingEvent.Post;
import net.minecraftforge.client.event.RenderLivingEvent.Pre;
import net.minecraftforge.client.event.ScreenEvent.Init;
import net.minecraftforge.client.event.ScreenEvent.Opening;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public final class ClientEvents {
  public static final KeyMapping EXAM_HISTORY =
      new KeyMapping(
          "key.spelllearn.tablet",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          74,
          "key.categories.spelllearn");
  public static final KeyMapping DUO_YES =
      new KeyMapping(
          "key.spelllearn.duo_yes",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          89,
          "key.categories.spelllearn");
  public static final KeyMapping DUO_NO =
      new KeyMapping(
          "key.spelllearn.duo_no",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          78,
          "key.categories.spelllearn");
  public static final KeyMapping SPEAK_DONE =
      new KeyMapping(
          "key.spelllearn.speak_done",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          257,
          "key.categories.spelllearn");
  public static final KeyMapping SPELL_CAST =
      new KeyMapping(
          "key.spelllearn.spell_cast",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          82,
          "key.categories.spelllearn");
  public static final KeyMapping SPELL_VOICE =
      new KeyMapping(
          "key.spelllearn.spell_voice",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          86,
          "key.categories.spelllearn");
  public static final KeyMapping LEARN_CODEX =
      new KeyMapping(
          "key.spelllearn.learn",
          KeyConflictContext.IN_GAME,
          Type.KEYSYM,
          75,
          "key.categories.spelllearn");
  private static final Set<ResourceLocation> HIDDEN =
      Set.of(
          VanillaGuiOverlay.HOTBAR.id(),
          VanillaGuiOverlay.CROSSHAIR.id(),
          VanillaGuiOverlay.PLAYER_HEALTH.id(),
          VanillaGuiOverlay.ARMOR_LEVEL.id(),
          VanillaGuiOverlay.FOOD_LEVEL.id(),
          VanillaGuiOverlay.AIR_LEVEL.id(),
          VanillaGuiOverlay.MOUNT_HEALTH.id(),
          VanillaGuiOverlay.JUMP_BAR.id(),
          VanillaGuiOverlay.EXPERIENCE_BAR.id(),
          VanillaGuiOverlay.ITEM_NAME.id(),
          VanillaGuiOverlay.RECORD_OVERLAY.id(),
          VanillaGuiOverlay.CHAT_PANEL.id());

  private ClientEvents() {}

  public static void init(IEventBus modBus) {
    ModLoadingContext.get()
        .registerExtensionPoint(
            ConfigScreenHandler.ConfigScreenFactory.class,
            () ->
                new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new ApiScreen(parent)));
    modBus.addListener(ClientEvents::setup);
    modBus.addListener(ClientEvents::overlays);
    modBus.addListener(ClientEvents::keys);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::commands);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::screenInit);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::tick);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::logout);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::chat);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::hideVanilla);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::hideHand);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::hideHighlight);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::frame);
    MinecraftForge.EVENT_BUS.addListener(BattleFx::fov);
    MinecraftForge.EVENT_BUS.addListener(BattleFx::camera);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::livingPre);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::livingPost);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::freezeMovement);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::noInteract);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::noScroll);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::noPause);
    MinecraftForge.EVENT_BUS.addListener(ClientEvents::drainKeys);
    MinecraftForge.EVENT_BUS.addListener(MobBubbles::render);
    MinecraftForge.EVENT_BUS.addListener(BattlePlates::render);
  }

  private static void freezeMovement(MovementInputUpdateEvent e) {
    if (ClientBattle.locked()) {
      Input in = e.getInput();
      in.forwardImpulse = 0.0F;
      in.leftImpulse = 0.0F;
      in.up = in.down = in.left = in.right = false;
      in.jumping = false;
      in.shiftKeyDown = false;
    }
  }

  private static void noInteract(InteractionKeyMappingTriggered e) {
    if (ClientBattle.locked()) {
      e.setSwingHand(false);
      e.setCanceled(true);
    }
  }

  private static void noScroll(MouseScrollingEvent e) {
    if (ClientBattle.locked() && Minecraft.getInstance().screen == null) {
      e.setCanceled(true);
    }
  }

  private static void noPause(Opening e) {
    if (ClientBattle.locked() && e.getNewScreen() instanceof PauseScreen) {
      e.setCanceled(true);
    }
  }

  private static void drainKeys(ClientTickEvent e) {
    if (e.phase == Phase.START && ClientBattle.locked()) {
      Options o = Minecraft.getInstance().options;

      for (KeyMapping k : o.keyHotbarSlots) {
        while (k.consumeClick()) {}
      }

      for (KeyMapping k : new KeyMapping[] {o.keyDrop, o.keySwapOffhand, o.keyInventory}) {
        while (k.consumeClick()) {}
      }
    }
  }

  private static void keys(RegisterKeyMappingsEvent e) {
    e.register(EXAM_HISTORY);
    e.register(DUO_YES);
    e.register(DUO_NO);
    e.register(SPEAK_DONE);
    e.register(SPELL_CAST);
    e.register(SPELL_VOICE);
    e.register(LEARN_CODEX);
  }

  private static void setup(FMLClientSetupEvent e) {
    ClientConfig.load();
    ListeningMode.recover();
    Voice.loadAsync(Minecraft.getInstance().gameDirectory.toPath(), ClientBattle.lang());
  }

  private static void overlays(RegisterGuiOverlaysEvent e) {
    e.registerBelowAll(
        "battle_backdrop", (gui, g, partialTick, sw, sh) -> ShowHud.renderBackdrop(g, sw, sh));
    e.registerAboveAll("plates", (gui, g, partialTick, sw, sh) -> BattlePlates.renderGui(g));
    e.registerAboveAll("bubbles", (gui, g, partialTick, sw, sh) -> MobBubbles.renderGui(g));
    e.registerAboveAll("battle", new BattleHud());
    e.registerAboveAll("notices", (gui, g, partialTick, sw, sh) -> Notices.render(g, sw, sh));
  }

  private static void commands(RegisterClientCommandsEvent e) {
    LearningCommands.register(e.getDispatcher());
  }

  /** Put an AI settings button on the title screen, pause menu and world creation screen. */
  private static void screenInit(Init.Post e) {
    Screen screen = e.getScreen();
    if (!(screen instanceof TitleScreen)
        && !(screen instanceof PauseScreen)
        && !(screen instanceof CreateWorldScreen)) {
      return;
    }
    Button button =
        Button.builder(
                Component.translatableWithFallback("spelllearn.settings.open", "AI Settings"),
                b -> Minecraft.getInstance().setScreen(new ApiScreen(screen)))
            .bounds(Math.max(8, screen.width - 124), 8, 116, 20)
            .build();
    e.addListener(button);
  }

  private static void tick(ClientTickEvent e) {
    if (e.phase == Phase.END) {
      Session.tickCurrent();
      LearningClient.tick();
      ClientBattle.tick();
      BattleFx.tick();
      Spectator.tick();

      while (EXAM_HISTORY.consumeClick()) {
        ExamHistoryScreen.open();
      }

      while (SPEAK_DONE.consumeClick()) {
        Session.onIeltsDoneKey();
      }

      while (SPELL_CAST.consumeClick()) {
        LearningClient.quickCast();
      }

      while (SPELL_VOICE.consumeClick()) {
        LearningClient.startVoice();
      }

      while (LEARN_CODEX.consumeClick()) {
        LearningClient.openScreen();
      }

      ClientBattle.duoKeys();
    }
  }

  private static void chat(Chat e) {
    Session s = Session.current();
    if (s != null && s.mode == Session.Mode.BATTLE && s.phase != Session.Phase.RESULT) {
      e.setPosY(Math.min(e.getPosY(), BattleHud.panelTop(e.getWindow().getGuiScaledHeight()) - 4));
    }
  }

  private static void hideVanilla(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre e) {
    if (ShowHud.active() && HIDDEN.contains(e.getOverlay().id())) {
      e.setCanceled(true);
    }
  }

  private static void hideHighlight(RenderHighlightEvent e) {
    if (ShowHud.active()) {
      e.setCanceled(true);
    }
  }

  private static void hideHand(RenderHandEvent e) {
    if (ShowHud.active()) {
      e.setCanceled(true);
    }
  }

  private static void frame(RenderTickEvent e) {
    if (e.phase == Phase.START) {
      Session.frameCurrent();
      Spectator.frame();
      BattleFx.frame();
    }
  }

  private static void livingPre(Pre<?, ?> e) {
    BattleFx.renderPre(e);
  }

  private static void livingPost(Post<?, ?> e) {
    BattleFx.renderPost(e);
  }

  private static void logout(LoggingOut e) {
    Session.stopCurrent(false);
    ClientBattle.logout();
    LearningClient.logout();
    MobBubbles.clear();
    BattlePlates.clear();
    Notices.clear();
  }
}
