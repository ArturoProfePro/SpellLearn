package com.freestyle.mod.client;

import com.freestyle.mod.Config;
import com.freestyle.mod.battle.BeatInfo;
import com.freestyle.mod.battle.RhymeBank;
import com.freestyle.mod.net.Net;
import com.freestyle.mod.server.WorldSetup;
import com.freestyle.mod.voice.Mic;
import com.freestyle.mod.voice.Voice;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;

public final class FriCommands {
  private FriCommands() {}

  public static void register(CommandDispatcher<CommandSourceStack> d) {
    d.register(
        (LiteralArgumentBuilder)
            Commands.literal("voice")
                .executes(
                    c -> {
                      if (busy()) {
                        return 0;
                      }

                      Minecraft mc = Minecraft.getInstance();
                      mc.tell(() -> mc.setScreen(new MicScreen(null)));
                      return 1;
                    }));
    d.register(buildRoot("fri"));
    d.register(buildIeltsRoot());
  }

  private static LiteralArgumentBuilder<CommandSourceStack> buildIeltsRoot() {
    LiteralArgumentBuilder<CommandSourceStack> root =
        Commands.literal("ielts").executes(c -> words("ielts"));
    root.then(Commands.literal("on").executes(c -> words("ielts on")));
    root.then(Commands.literal("off").executes(c -> words("ielts off")));
    root.then(Commands.literal("all").executes(c -> words("ielts all")));
    root.then(Commands.literal("speaking").executes(c -> words("ielts speaking")));
    root.then(Commands.literal("reading").executes(c -> words("ielts reading")));
    root.then(Commands.literal("listening").executes(c -> words("ielts listening")));
    root.then(Commands.literal("writing").executes(c -> words("ielts writing")));
    root.then(Commands.literal("plan").executes(c -> words("plan")));
    root.then(
        Commands.literal("mistakes")
            .executes(c -> words("mistakes"))
            .then(
                Commands.argument("player", StringArgumentType.word())
                    .executes(
                        c -> words("mistakes " + StringArgumentType.getString(c, "player")))));
    root.then(
        Commands.literal("history")
            .executes(c -> words("history"))
            .then(
                Commands.argument("player", StringArgumentType.word())
                    .executes(c -> words("history " + StringArgumentType.getString(c, "player")))));
    root.then(Commands.literal("monitor").executes(c -> words("monitor")));
    root.then(Commands.literal("reset").executes(c -> resetAll()));
    root.then(Commands.literal("api").executes(c -> api()));
    root.then(
        Commands.literal("stop")
            .executes(
                c -> {
                  Session.stopCurrent(true);
                  return 1;
                }));
    root.then(
        Commands.literal("tablet")
            .executes(
                c -> {
                  Minecraft mc = Minecraft.getInstance();
                  mc.tell(TabletScreen::open);
                  return 1;
                }));
    root.then(
        Commands.literal("mode")
            .executes(c -> words("ielts"))
            .then(Commands.literal("on").executes(c -> words("ielts on")))
            .then(Commands.literal("all").executes(c -> words("ielts all")))
            .then(Commands.literal("plan").executes(c -> words("ielts plan")))
            .then(Commands.literal("speaking").executes(c -> words("ielts speaking")))
            .then(Commands.literal("reading").executes(c -> words("ielts reading")))
            .then(Commands.literal("listening").executes(c -> words("ielts listening")))
            .then(Commands.literal("writing").executes(c -> words("ielts writing")))
            .then(Commands.literal("off").executes(c -> words("ielts off"))));
    root.then(
        Commands.literal("exam")
            .then(Commands.literal("reading").executes(c -> words("exam reading")))
            .then(Commands.literal("listening").executes(c -> words("exam listening")))
            .then(Commands.literal("writing").executes(c -> words("exam writing")))
            .then(Commands.literal("speaking").executes(c -> words("exam speaking"))));
    root.then(
        Commands.literal("mic")
            .executes(c -> listMics())
            .then(
                Commands.argument("index", IntegerArgumentType.integer(0))
                    .executes(FriCommands::pickMic)));
    root.then(
        Commands.literal("setup")
            .executes(c -> openSetup())
            .then(
                Commands.literal("reset")
                    .executes(c -> setupReset(""))
                    .then(
                        Commands.argument("player", StringArgumentType.word())
                            .executes(
                                c -> setupReset(StringArgumentType.getString(c, "player"))))));
    root.then(
        Commands.literal("blindtimer")
            .executes(c -> setBlindTimer(""))
            .then(Commands.literal("off").executes(c -> setBlindTimer("off")))
            .then(Commands.literal("auto").executes(c -> setBlindTimer("auto")))
            .then(Commands.literal("on").executes(c -> setBlindTimer("on"))));
    root.then(
        Commands.literal("drill")
            .executes(
                c -> {
                  Minecraft mc = Minecraft.getInstance();
                  mc.tell(() -> ClientIelts.openGrammarDrill(-1, -1, "Grammar Coach", 1, 60));
                  return 1;
                }));
    root.then(
        Commands.literal("ai")
            .executes(c -> aiStatus())
            .then(Commands.literal("test").executes(c -> aiTest())));
    return root;
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(String rootName) {
    LiteralArgumentBuilder<CommandSourceStack> fri =
        (LiteralArgumentBuilder)
            ((LiteralArgumentBuilder)
                    ((LiteralArgumentBuilder)
                            ((LiteralArgumentBuilder)
                                    ((LiteralArgumentBuilder)
                                            ((LiteralArgumentBuilder)
                                                    ((LiteralArgumentBuilder)
                                                            ((LiteralArgumentBuilder)
                                                                    ((LiteralArgumentBuilder)
                                                                            ((LiteralArgumentBuilder)
                                                                                    ((LiteralArgumentBuilder)
                                                                                            ((LiteralArgumentBuilder)
                                                                                                    ((LiteralArgumentBuilder)
                                                                                                            ((LiteralArgumentBuilder)
                                                                                                                    Commands
                                                                                                                        .literal(
                                                                                                                            rootName)
                                                                                                                        .then(
                                                                                                                            ((LiteralArgumentBuilder)
                                                                                                                                    Commands
                                                                                                                                        .literal(
                                                                                                                                            "test")
                                                                                                                                        .executes(
                                                                                                                                            c ->
                                                                                                                                                test(
                                                                                                                                                    "m90",
                                                                                                                                                    8)))
                                                                                                                                .then(
                                                                                                                                    ((RequiredArgumentBuilder)
                                                                                                                                            Commands
                                                                                                                                                .argument(
                                                                                                                                                    "beat",
                                                                                                                                                    StringArgumentType
                                                                                                                                                        .word())
                                                                                                                                                .suggests(
                                                                                                                                                    (c,
                                                                                                                                                        b) -> {
                                                                                                                                                      for (BeatInfo
                                                                                                                                                          info :
                                                                                                                                                              BeatInfo
                                                                                                                                                                  .all()) {
                                                                                                                                                        b
                                                                                                                                                            .suggest(
                                                                                                                                                                info
                                                                                                                                                                    .id());
                                                                                                                                                      }

                                                                                                                                                      return b
                                                                                                                                                          .buildFuture();
                                                                                                                                                    })
                                                                                                                                                .executes(
                                                                                                                                                    c ->
                                                                                                                                                        test(
                                                                                                                                                            StringArgumentType
                                                                                                                                                                .getString(
                                                                                                                                                                    c,
                                                                                                                                                                    "beat"),
                                                                                                                                                            8)))
                                                                                                                                        .then(
                                                                                                                                            Commands
                                                                                                                                                .argument(
                                                                                                                                                    "lines",
                                                                                                                                                    IntegerArgumentType
                                                                                                                                                        .integer(
                                                                                                                                                            2,
                                                                                                                                                            32))
                                                                                                                                                .executes(
                                                                                                                                                    c ->
                                                                                                                                                        test(
                                                                                                                                                            StringArgumentType
                                                                                                                                                                .getString(
                                                                                                                                                                    c,
                                                                                                                                                                    "beat"),
                                                                                                                                                            IntegerArgumentType
                                                                                                                                                                .getInteger(
                                                                                                                                                                    c,
                                                                                                                                                                    "lines")))))))
                                                                                                                .then(
                                                                                                                    Commands
                                                                                                                        .literal(
                                                                                                                            "calibrate")
                                                                                                                        .executes(
                                                                                                                            c ->
                                                                                                                                calibrate())))
                                                                                                        .then(
                                                                                                            Commands
                                                                                                                .literal(
                                                                                                                    "stop")
                                                                                                                .executes(
                                                                                                                    c -> {
                                                                                                                      Session
                                                                                                                          .stopCurrent(
                                                                                                                              true);
                                                                                                                      return 1;
                                                                                                                    })))
                                                                                                .then(
                                                                                                    ((LiteralArgumentBuilder)
                                                                                                            Commands
                                                                                                                .literal(
                                                                                                                    "offset")
                                                                                                                .executes(
                                                                                                                    c -> {
                                                                                                                      Session
                                                                                                                          .say(
                                                                                                                              Component
                                                                                                                                  .translatableWithFallback(
                                                                                                                                      "freestyle.offset.show",
                                                                                                                                      "Задержка микрофона: %s мс",
                                                                                                                                      new Object
                                                                                                                                          [] {
                                                                                                                                        ClientConfig
                                                                                                                                            .latencyMs
                                                                                                                                      })
                                                                                                                                  .withStyle(
                                                                                                                                      ChatFormatting
                                                                                                                                          .GRAY));
                                                                                                                      return 1;
                                                                                                                    }))
                                                                                                        .then(
                                                                                                            Commands
                                                                                                                .argument(
                                                                                                                    "ms",
                                                                                                                    IntegerArgumentType
                                                                                                                        .integer(
                                                                                                                            -1000,
                                                                                                                            1000))
                                                                                                                .executes(
                                                                                                                    c -> {
                                                                                                                      ClientConfig
                                                                                                                              .latencyMs =
                                                                                                                          IntegerArgumentType
                                                                                                                              .getInteger(
                                                                                                                                  c,
                                                                                                                                  "ms");
                                                                                                                      ClientConfig
                                                                                                                          .save();
                                                                                                                      Session
                                                                                                                          .say(
                                                                                                                              Component
                                                                                                                                  .translatableWithFallback(
                                                                                                                                      "freestyle.offset.set",
                                                                                                                                      "Задержка: %s мс",
                                                                                                                                      new Object
                                                                                                                                          [] {
                                                                                                                                        ClientConfig
                                                                                                                                            .latencyMs
                                                                                                                                      })
                                                                                                                                  .withStyle(
                                                                                                                                      ChatFormatting
                                                                                                                                          .GREEN));
                                                                                                                      return 1;
                                                                                                                    }))))
                                                                                        .then(
                                                                                            ((LiteralArgumentBuilder)
                                                                                                    Commands
                                                                                                        .literal(
                                                                                                            "mic")
                                                                                                        .executes(
                                                                                                            c ->
                                                                                                                listMics()))
                                                                                                .then(
                                                                                                    Commands
                                                                                                        .argument(
                                                                                                            "index",
                                                                                                            IntegerArgumentType
                                                                                                                .integer(
                                                                                                                    0))
                                                                                                        .executes(
                                                                                                            FriCommands
                                                                                                                ::pickMic))))
                                                                                .then(
                                                                                    Commands
                                                                                        .literal(
                                                                                            "name")
                                                                                        .executes(
                                                                                            c ->
                                                                                                name())))
                                                                        .then(
                                                                            Commands.literal(
                                                                                    "tablet")
                                                                                .executes(
                                                                                    c -> {
                                                                                      Minecraft mc =
                                                                                          Minecraft
                                                                                              .getInstance();
                                                                                      mc.tell(
                                                                                          TabletScreen
                                                                                              ::open);
                                                                                      return 1;
                                                                                    })))
                                                                .then(
                                                                    ((LiteralArgumentBuilder)
                                                                            ((LiteralArgumentBuilder)
                                                                                    ((LiteralArgumentBuilder)
                                                                                            ((LiteralArgumentBuilder)
                                                                                                    ((LiteralArgumentBuilder)
                                                                                                            Commands
                                                                                                                .literal(
                                                                                                                    "setup")
                                                                                                                .executes(
                                                                                                                    c ->
                                                                                                                        openSetup()))
                                                                                                        .then(
                                                                                                            Commands
                                                                                                                .literal(
                                                                                                                    "fast")
                                                                                                                .then(
                                                                                                                    Commands
                                                                                                                        .argument(
                                                                                                                            "alias",
                                                                                                                            StringArgumentType
                                                                                                                                .greedyString())
                                                                                                                        .executes(
                                                                                                                            c ->
                                                                                                                                setup(
                                                                                                                                    StringArgumentType
                                                                                                                                        .getString(
                                                                                                                                            c,
                                                                                                                                            "alias"),
                                                                                                                                    "fast")))))
                                                                                                .then(
                                                                                                    Commands
                                                                                                        .literal(
                                                                                                            "accurate")
                                                                                                        .then(
                                                                                                            Commands
                                                                                                                .argument(
                                                                                                                    "alias",
                                                                                                                    StringArgumentType
                                                                                                                        .greedyString())
                                                                                                                .executes(
                                                                                                                    c ->
                                                                                                                        setup(
                                                                                                                            StringArgumentType
                                                                                                                                .getString(
                                                                                                                                    c,
                                                                                                                                    "alias"),
                                                                                                                            "accurate")))))
                                                                                        .then(
                                                                                            Commands
                                                                                                .literal(
                                                                                                    "ai")
                                                                                                .then(
                                                                                                    Commands
                                                                                                        .argument(
                                                                                                            "alias",
                                                                                                            StringArgumentType
                                                                                                                .greedyString())
                                                                                                        .executes(
                                                                                                            c ->
                                                                                                                setup(
                                                                                                                    StringArgumentType
                                                                                                                        .getString(
                                                                                                                            c,
                                                                                                                            "alias"),
                                                                                                                    "fast")))))
                                                                                .then(
                                                                                    Commands
                                                                                        .literal(
                                                                                            "rhythm")
                                                                                        .then(
                                                                                            Commands
                                                                                                .argument(
                                                                                                    "alias",
                                                                                                    StringArgumentType
                                                                                                        .greedyString())
                                                                                                .executes(
                                                                                                    c ->
                                                                                                        setup(
                                                                                                            StringArgumentType
                                                                                                                .getString(
                                                                                                                    c,
                                                                                                                    "alias"),
                                                                                                            "rhythm")))))
                                                                        .then(
                                                                            ((LiteralArgumentBuilder)
                                                                                    Commands
                                                                                        .literal(
                                                                                            "reset")
                                                                                        .executes(
                                                                                            c ->
                                                                                                setupReset(
                                                                                                    "")))
                                                                                .then(
                                                                                    Commands
                                                                                        .argument(
                                                                                            "player",
                                                                                            StringArgumentType
                                                                                                .word())
                                                                                        .executes(
                                                                                            c ->
                                                                                                setupReset(
                                                                                                    StringArgumentType
                                                                                                        .getString(
                                                                                                            c,
                                                                                                            "player")))))))
                                                        .then(
                                                            ((LiteralArgumentBuilder)
                                                                    ((LiteralArgumentBuilder)
                                                                            Commands.literal(
                                                                                    "progress")
                                                                                .executes(
                                                                                    c ->
                                                                                        progress(
                                                                                            "show",
                                                                                            "")))
                                                                        .then(
                                                                            ((LiteralArgumentBuilder)
                                                                                    Commands
                                                                                        .literal(
                                                                                            "reset")
                                                                                        .executes(
                                                                                            c ->
                                                                                                progress(
                                                                                                    "reset",
                                                                                                    "")))
                                                                                .then(
                                                                                    Commands
                                                                                        .argument(
                                                                                            "player",
                                                                                            StringArgumentType
                                                                                                .word())
                                                                                        .executes(
                                                                                            c ->
                                                                                                progress(
                                                                                                    "reset",
                                                                                                    StringArgumentType
                                                                                                        .getString(
                                                                                                            c,
                                                                                                            "player"))))))
                                                                .then(
                                                                    Commands.literal("set")
                                                                        .then(
                                                                            Commands.argument(
                                                                                    "mob",
                                                                                    ResourceLocationArgument
                                                                                        .id())
                                                                                .then(
                                                                                    Commands
                                                                                        .argument(
                                                                                            "wins",
                                                                                            IntegerArgumentType
                                                                                                .integer(
                                                                                                    0,
                                                                                                    100))
                                                                                        .executes(
                                                                                            c ->
                                                                                                progress(
                                                                                                    "set",
                                                                                                    ResourceLocationArgument
                                                                                                            .getId(
                                                                                                                c,
                                                                                                                "mob")
                                                                                                        + " "
                                                                                                        + IntegerArgumentType
                                                                                                            .getInteger(
                                                                                                                c,
                                                                                                                "wins"))))))))
                                                .then(
                                                    ((LiteralArgumentBuilder)
                                                            ((LiteralArgumentBuilder)
                                                                    Commands.literal("loyalty")
                                                                        .executes(
                                                                            c ->
                                                                                loyalty(
                                                                                    "show", 0, "")))
                                                                .then(
                                                                    Commands.literal("set")
                                                                        .then(
                                                                            ((RequiredArgumentBuilder)
                                                                                    Commands
                                                                                        .argument(
                                                                                            "value",
                                                                                            IntegerArgumentType
                                                                                                .integer(
                                                                                                    -100,
                                                                                                    100))
                                                                                        .executes(
                                                                                            c ->
                                                                                                loyalty(
                                                                                                    "set",
                                                                                                    IntegerArgumentType
                                                                                                        .getInteger(
                                                                                                            c,
                                                                                                            "value"),
                                                                                                    "")))
                                                                                .then(
                                                                                    Commands
                                                                                        .argument(
                                                                                            "player",
                                                                                            StringArgumentType
                                                                                                .word())
                                                                                        .executes(
                                                                                            c ->
                                                                                                loyalty(
                                                                                                    "set",
                                                                                                    IntegerArgumentType
                                                                                                        .getInteger(
                                                                                                            c,
                                                                                                            "value"),
                                                                                                    StringArgumentType
                                                                                                        .getString(
                                                                                                            c,
                                                                                                            "player")))))))
                                                        .then(
                                                            Commands.literal("chance")
                                                                .then(
                                                                    Commands.argument(
                                                                            "percent",
                                                                            IntegerArgumentType
                                                                                .integer(0, 100))
                                                                        .executes(
                                                                            c ->
                                                                                loyalty(
                                                                                    "chance",
                                                                                    IntegerArgumentType
                                                                                        .getInteger(
                                                                                            c,
                                                                                            "percent"),
                                                                                    ""))))))
                                        .then(Commands.literal("api").executes(c -> api())))
                                .then(
                                    ((LiteralArgumentBuilder)
                                            ((LiteralArgumentBuilder)
                                                    Commands.literal("words")
                                                        .executes(c -> words("words")))
                                                .then(
                                                    Commands.literal("easy")
                                                        .executes(c -> words("words easy"))))
                                        .then(
                                            Commands.literal("normal")
                                                .executes(c -> words("words normal")))))
                        .then(
                            ((LiteralArgumentBuilder)
                                    ((LiteralArgumentBuilder)
                                            ((LiteralArgumentBuilder)
                                                    ((LiteralArgumentBuilder)
                                                            ((LiteralArgumentBuilder)
                                                                    ((LiteralArgumentBuilder)
                                                                            ((LiteralArgumentBuilder)
                                                                                    Commands
                                                                                        .literal(
                                                                                            "ielts")
                                                                                        .executes(
                                                                                            c ->
                                                                                                words(
                                                                                                    "ielts")))
                                                                                .then(
                                                                                    Commands
                                                                                        .literal(
                                                                                            "on")
                                                                                        .executes(
                                                                                            c ->
                                                                                                words(
                                                                                                    "ielts on"))))
                                                                        .then(
                                                                            Commands.literal("all")
                                                                                .executes(
                                                                                    c ->
                                                                                        words(
                                                                                            "ielts all"))))
                                                                .then(
                                                                    Commands.literal("speaking")
                                                                        .executes(
                                                                            c ->
                                                                                words(
                                                                                    "ielts speaking"))))
                                                        .then(
                                                            Commands.literal("reading")
                                                                .executes(
                                                                    c -> words("ielts reading"))))
                                                .then(
                                                    Commands.literal("listening")
                                                        .executes(c -> words("ielts listening"))))
                                        .then(
                                            Commands.literal("writing")
                                                .executes(c -> words("ielts writing"))))
                                .then(Commands.literal("plan").executes(c -> words("ielts plan")))
                                .then(Commands.literal("off").executes(c -> words("ielts off"))))
                        .then(
                            ((LiteralArgumentBuilder)
                                    ((LiteralArgumentBuilder)
                                            Commands.literal("exam")
                                                .then(
                                                    Commands.literal("reading")
                                                        .executes(c -> words("exam reading"))))
                                        .then(
                                            Commands.literal("listening")
                                                .executes(c -> words("exam listening"))))
                                .then(
                                    Commands.literal("writing")
                                        .executes(c -> words("exam writing"))))
                        .then(
                            ((LiteralArgumentBuilder)
                                    Commands.literal("ai").executes(c -> aiStatus()))
                                .then(Commands.literal("test").executes(c -> aiTest()))))
                .then(
                    ((LiteralArgumentBuilder)
                            Commands.literal("sim")
                                .then(
                                    Commands.literal("off")
                                        .executes(
                                            c -> {
                                              ClientBattle.setSim(-1.0);
                                              Session.say(
                                                  Component.translatableWithFallback(
                                                          "freestyle.sim.off",
                                                          "Симуляция выключена, в баттле снова слушаю микрофон.")
                                                      .withStyle(ChatFormatting.GRAY));
                                              return 1;
                                            })))
                        .then(
                            Commands.argument("accuracy", DoubleArgumentType.doubleArg(0.0, 1.0))
                                .executes(
                                    c -> {
                                      double v = DoubleArgumentType.getDouble(c, "accuracy");
                                      ClientBattle.setSim(v);
                                      Session.say(
                                          Component.translatableWithFallback(
                                                  "freestyle.sim.on",
                                                  "Симуляция: в баттлах без микрофона, точность %s%%",
                                                  new Object[] {Math.round(v * 100.0)})
                                              .withStyle(ChatFormatting.GRAY));
                                      return 1;
                                    })));
    fri.then(Commands.literal("plan").executes(c -> words("plan")));
    fri.then(Commands.literal("mistakes").executes(c -> words("mistakes")));
    return fri;
  }

  private static boolean voiceReady() {
    String lang = ClientBattle.lang();
    return ClientBattle.voiceReady(
        lang,
        c ->
            Session.say(
                c.copy()
                    .withStyle(Voice.loading(lang) ? ChatFormatting.YELLOW : ChatFormatting.RED)));
  }

  private static int progress(String action, String target) {
    Net.toServer(new Net.ProgressCmd(action, target));
    return 1;
  }

  private static int loyalty(String action, int value, String target) {
    Net.toServer(new Net.LoyaltyCmd(action, value, target));
    return 1;
  }

  private static int aiStatus() {
    Net.toServer(new Net.AiCmd("status"));
    return 1;
  }

  private static int words(String action) {
    Net.toServer(new Net.AiCmd(action));
    return 1;
  }

  private static int api() {
    if (busy()) {
      return 0;
    } else if (!ClientBattle.host()) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.api.not_host", "Ключи судьи задаёт хозяин мира.")
              .withStyle(ChatFormatting.YELLOW));
      return 0;
    } else {
      Minecraft mc = Minecraft.getInstance();
      mc.tell(() -> mc.setScreen(new ApiScreen(null)));
      return 1;
    }
  }

  private static int name() {
    if (!ClientBattle.setupDone()) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.name.none", "Псевдоним ещё не выбран: /fri setup")
              .withStyle(ChatFormatting.YELLOW));
      return 0;
    } else {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.name.show",
                  "Твой псевдоним: %s (в этом мире не меняется)",
                  new Object[] {ClientBattle.alias()})
              .withStyle(ChatFormatting.AQUA));
      return 1;
    }
  }

  private static int setup(String alias, String mode) {
    if (ClientBattle.host()
        && WorldSetup.ai(mode)
        && !ClientConfig.judgeReady(WorldSetup.mode(mode))) {
      Session.say(
          (!ClientConfig.groqKey.isBlank()
                  ? Component.translatableWithFallback(
                      "freestyle.setup.no_gemini",
                      "Точный судья работает только с ключом Gemini (ai_key). С ключом Groq — быстрый судья.")
                  : Component.translatableWithFallback(
                      "freestyle.setup.no_key",
                      "Для ИИ-экзаменатора нужен ключ Gemini, Groq или OpenCode: «Настройки IELTS Mod» или /ielts api."))
              .withStyle(ChatFormatting.YELLOW));
      return 0;
    } else {
      ClientBattle.choose(alias, mode);
      return 1;
    }
  }

  private static int openSetup() {
    if (ClientBattle.setupDone()) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.setup.already",
                  "Псевдоним и судья уже выбраны — в этом мире они не меняются.")
              .withStyle(ChatFormatting.YELLOW));
      return 0;
    } else {
      Minecraft mc = Minecraft.getInstance();
      mc.tell(() -> mc.setScreen(new SetupScreen(ClientBattle.alias())));
      return 1;
    }
  }

  private static int setupReset(String target) {
    Net.toServer(new Net.SetupReset(target));
    return 1;
  }

  private static int aiTest() {
    Net.toServer(new Net.AiCmd("test"));
    return 1;
  }

  private static int resetAll() {
    Net.toServer(new Net.AiCmd("reset"));
    Session.stopCurrent(true);
    Minecraft mc = Minecraft.getInstance();
    mc.tell(
        () -> {
          if (mc.screen instanceof IeltsReadingScreen
              || mc.screen instanceof IeltsListeningScreen
              || mc.screen instanceof IeltsWritingScreen) {
            mc.setScreen(null);
          }
        });
    return 1;
  }

  private static boolean busy() {
    if (!Session.inBattle()) {
      return false;
    }

    Session.say(
        Component.translatableWithFallback(
                "freestyle.busy", "Сейчас идёт экзамен. Прервать его: /ielts stop")
            .withStyle(ChatFormatting.YELLOW));
    return true;
  }

  private static int test(String beatId, int lines) {
    if (busy()) {
      return 0;
    }

    BeatInfo beat = BeatInfo.find(beatId);
    if (beat == null) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.test.no_beat", "Нет такого бита: %s", new Object[] {beatId})
              .withStyle(ChatFormatting.RED));
      return 0;
    }

    if (!voiceReady()) {
      return 0;
    }

    List<String> words =
        RhymeBank.forRounds(
                ClientBattle.lang(),
                1,
                0,
                1,
                lines,
                (Boolean) Config.MAT.get(),
                false,
                new Random(),
                new ArrayList<>())
            .get(0);

    try {
      Session.startRound(beat, words);
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.test.started",
                  "Раунд: %s, %s строк. Заканчивай каждую строку словом в рамке.",
                  new Object[] {beat.id(), lines})
              .withStyle(ChatFormatting.GRAY));
    } catch (Exception e) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.start.failed",
                  "Не удалось начать: %s",
                  new Object[] {String.valueOf(e.getMessage())})
              .withStyle(ChatFormatting.RED));
    }

    return 1;
  }

  private static int calibrate() {
    if (busy()) {
      return 0;
    }

    try {
      Session.startCalibration(BeatInfo.find("m90"));
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.calibrate.started",
                  "Два такта отсчёта, потом говори коротко «та» на каждый щелчок.")
              .withStyle(ChatFormatting.GRAY));
    } catch (Exception e) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.start.failed",
                  "Не удалось начать: %s",
                  new Object[] {String.valueOf(e.getMessage())})
              .withStyle(ChatFormatting.RED));
    }

    return 1;
  }

  private static int listMics() {
    List<String> mics = Mic.devices();
    Component now =
        ClientConfig.mic.isEmpty()
            ? Component.translatableWithFallback("freestyle.mic.default", "по умолчанию")
            : Component.literal(ClientConfig.mic);
    Session.say(
        Component.translatableWithFallback(
                "freestyle.mic.list", "Микрофоны (сейчас: %s):", new Object[] {now})
            .withStyle(ChatFormatting.GRAY));

    for (int i = 0; i < mics.size(); i++) {
      Session.say(
          Component.literal(i + " ")
              .withStyle(ChatFormatting.WHITE)
              .append(Component.literal(mics.get(i)).withStyle(ChatFormatting.GRAY)));
    }

    Session.say(
        Component.translatableWithFallback("freestyle.mic.pick", "Выбрать: /ielts mic <номер>")
            .withStyle(ChatFormatting.GRAY));
    return 1;
  }

  private static int setBlindTimer(String mode) {
    if (mode != null && !mode.isBlank()) {
      ClientConfig.blindTimer = ClientConfig.normalizeBlindTimer(mode);
      ClientConfig.save();
    }
    String cur = ClientConfig.normalizeBlindTimer(ClientConfig.blindTimer);
    String desc =
        switch (cur) {
          case "on" -> "ON (timer hidden on all Speaking turns)";
          case "auto" -> "AUTO (timer hidden on Part 2/3 & Bosses)";
          default -> "OFF (3-zone pace bar always visible)";
        };
    Session.say(
        Component.literal("[IELTS] Blind Timer: " + desc + " · /ielts blindtimer <off|auto|on>")
            .withStyle(ChatFormatting.AQUA));
    return 1;
  }

  private static int pickMic(CommandContext<CommandSourceStack> c) {
    List<String> mics = Mic.devices();
    int i = IntegerArgumentType.getInteger(c, "index");
    if (i >= mics.size()) {
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.mic.none", "Нет микрофона с номером %s", new Object[] {i})
              .withStyle(ChatFormatting.RED));
      return 0;
    } else {
      ClientConfig.mic = mics.get(i);
      ClientConfig.save();
      Session.say(
          Component.translatableWithFallback(
                  "freestyle.mic.set", "Микрофон: %s", new Object[] {ClientConfig.mic})
              .withStyle(ChatFormatting.GREEN));
      return 1;
    }
  }
}
