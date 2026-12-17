package com.spelllearn.mod.learning.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsOfflineBank;
import com.spelllearn.mod.battle.IeltsSkill;
import com.spelllearn.mod.learning.core.LearnerRace;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Operator-only debugging/testing command tree ({@code /learn-debug}); never shown to normal
 * players because every branch requires permission level 2.
 */
public final class LearningDebugCommands {
  private LearningDebugCommands() {}

  public static void onRegister(RegisterCommandsEvent event) {
    register(event.getDispatcher());
  }

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("learn-debug")
            .requires(source -> source.hasPermission(2))
            .then(
                Commands.literal("race")
                    .then(
                        Commands.literal("reset")
                            .executes(c -> resetRace(c, self(c)))
                            .then(
                                Commands.argument("player", EntityArgument.player())
                                    .executes(c -> resetRace(c, target(c)))))
                    .then(
                        Commands.literal("set")
                            .then(
                                Commands.argument("race", StringArgumentType.word())
                                    .executes(
                                        c ->
                                            setRace(
                                                c,
                                                self(c),
                                                StringArgumentType.getString(c, "race")))
                                    .then(
                                        Commands.argument("player", EntityArgument.player())
                                            .executes(
                                                c ->
                                                    setRace(
                                                        c,
                                                        target(c),
                                                        StringArgumentType.getString(
                                                            c, "race")))))))
            .then(
                Commands.literal("debug")
                    .then(
                        Commands.literal("on")
                            .executes(c -> setDebug(c, self(c), true))
                            .then(
                                Commands.argument("player", EntityArgument.player())
                                    .executes(c -> setDebug(c, target(c), true))))
                    .then(
                        Commands.literal("off")
                            .executes(c -> setDebug(c, self(c), false))
                            .then(
                                Commands.argument("player", EntityArgument.player())
                                    .executes(c -> setDebug(c, target(c), false)))))
            .then(
                Commands.literal("arena")
                    .executes(
                        c -> {
                          ServerPlayer player = self(c);
                          SpellLearnMod.LEARNING.onArena(player);
                          c.getSource()
                              .sendSuccess(
                                  () -> ok("debug arena prepared for " + name(player)), false);
                          return 1;
                        }))
            .then(
                Commands.literal("reset")
                    .executes(c -> resetProgress(c, self(c)))
                    .then(
                        Commands.argument("player", EntityArgument.player())
                            .executes(c -> resetProgress(c, target(c)))))
            .then(
                Commands.literal("charges")
                    .then(
                        Commands.argument("charges", IntegerArgumentType.integer(0, 5))
                            .executes(
                                c ->
                                    setCharges(
                                        c, self(c), IntegerArgumentType.getInteger(c, "charges")))
                            .then(
                                Commands.argument("player", EntityArgument.player())
                                    .executes(
                                        c ->
                                            setCharges(
                                                c,
                                                target(c),
                                                IntegerArgumentType.getInteger(c, "charges"))))))
            .then(
                Commands.literal("track")
                    .then(
                        Commands.argument("track", StringArgumentType.word())
                            .executes(
                                c -> setTrack(c, self(c), StringArgumentType.getString(c, "track")))
                            .then(
                                Commands.argument("player", EntityArgument.player())
                                    .executes(
                                        c ->
                                            setTrack(
                                                c,
                                                target(c),
                                                StringArgumentType.getString(c, "track"))))))
            .then(
                Commands.literal("wins")
                    .then(
                        Commands.literal("set")
                            .then(
                                Commands.argument("mob", StringArgumentType.word())
                                    .then(
                                        Commands.argument(
                                                "wins", IntegerArgumentType.integer(0, 1000))
                                            .executes(
                                                c ->
                                                    setWins(
                                                        c,
                                                        self(c),
                                                        StringArgumentType.getString(c, "mob"),
                                                        IntegerArgumentType.getInteger(c, "wins")))
                                            .then(
                                                Commands.argument("player", EntityArgument.player())
                                                    .executes(
                                                        c ->
                                                            setWins(
                                                                c,
                                                                target(c),
                                                                StringArgumentType.getString(
                                                                    c, "mob"),
                                                                IntegerArgumentType.getInteger(
                                                                    c, "wins")))))))
                    .then(
                        Commands.literal("reset")
                            .executes(c -> resetWins(c, self(c)))
                            .then(
                                Commands.argument("player", EntityArgument.player())
                                    .executes(c -> resetWins(c, target(c))))))
            .then(
                Commands.literal("bestiary")
                    .executes(c -> refreshBestiary(c, self(c)))
                    .then(
                        Commands.argument("player", EntityArgument.player())
                            .executes(c -> refreshBestiary(c, target(c)))))
            .then(
                Commands.literal("info")
                    .executes(c -> info(c, self(c)))
                    .then(
                        Commands.argument("player", EntityArgument.player())
                            .executes(c -> info(c, target(c)))))
            .then(
                Commands.literal("exam")
                    .then(
                        Commands.argument("skill", StringArgumentType.word())
                            .executes(
                                c ->
                                    openExam(
                                        c, self(c), StringArgumentType.getString(c, "skill"), ""))
                            .then(
                                Commands.argument("selector", StringArgumentType.word())
                                    .executes(
                                        c ->
                                            openExam(
                                                c,
                                                self(c),
                                                StringArgumentType.getString(c, "skill"),
                                                StringArgumentType.getString(c, "selector")))))));
  }

  private static ServerPlayer self(CommandContext<CommandSourceStack> ctx)
      throws CommandSyntaxException {
    return ctx.getSource().getPlayerOrException();
  }

  private static ServerPlayer target(CommandContext<CommandSourceStack> ctx)
      throws CommandSyntaxException {
    return EntityArgument.getPlayer(ctx, "player");
  }

  private static Component ok(String text) {
    return Component.literal("[LearnDebug] " + text);
  }

  private static String name(ServerPlayer player) {
    return player.getGameProfile().getName();
  }

  private static int resetRace(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
    if (!SpellLearnMod.LEARNING.debugResetRace(target)) {
      ctx.getSource().sendFailure(ok("could not reset race for " + name(target)));
      return 0;
    }
    ctx.getSource()
        .sendSuccess(
            () -> ok("race cleared for " + name(target) + "; race selection will open"), false);
    return 1;
  }

  private static int setRace(
      CommandContext<CommandSourceStack> ctx, ServerPlayer target, String rawRace) {
    Optional<LearnerRace> parsed = LearnerRace.parse(rawRace);
    if (parsed.isEmpty()) {
      ctx.getSource().sendFailure(ok("unknown race '" + rawRace + "' (use en, de or both)"));
      return 0;
    }
    if (!SpellLearnMod.LEARNING.debugSetRace(target, parsed.get())) {
      ctx.getSource().sendFailure(ok("could not set race for " + name(target)));
      return 0;
    }
    ctx.getSource()
        .sendSuccess(
            () -> ok("race " + name(target) + " = " + parsed.get().id() + " (locked)"), false);
    return 1;
  }

  private static int setDebug(
      CommandContext<CommandSourceStack> ctx, ServerPlayer target, boolean enabled) {
    if (!SpellLearnMod.LEARNING.debugSetDebug(target, enabled)) {
      ctx.getSource().sendFailure(ok("could not change debug mode"));
      return 0;
    }
    ctx.getSource()
        .sendSuccess(() -> ok("debug " + name(target) + " = " + (enabled ? "ON" : "OFF")), false);
    return 1;
  }

  private static int resetProgress(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
    SpellLearnMod.LEARNING.onReset(target);
    ctx.getSource().sendSuccess(() -> ok("learning progress reset for " + name(target)), false);
    return 1;
  }

  private static int setCharges(
      CommandContext<CommandSourceStack> ctx, ServerPlayer target, int charges) {
    if (!SpellLearnMod.LEARNING.debugSetCharges(target, charges)) {
      ctx.getSource().sendFailure(ok(name(target) + " has no active learning track"));
      return 0;
    }
    ctx.getSource().sendSuccess(() -> ok("charges " + name(target) + " = " + charges), false);
    return 1;
  }

  private static int setTrack(
      CommandContext<CommandSourceStack> ctx, ServerPlayer target, String rawTrack) {
    String track = rawTrack == null ? "" : rawTrack.strip().toLowerCase(java.util.Locale.ROOT);
    if (!SpellLearnMod.LEARNING.debugSetTrack(target, track)) {
      ctx.getSource().sendFailure(ok("track switch requires race 'both' and track en|de"));
      return 0;
    }
    ctx.getSource().sendSuccess(() -> ok("active track " + name(target) + " = " + track), false);
    return 1;
  }

  private static int setWins(
      CommandContext<CommandSourceStack> ctx, ServerPlayer target, String rawMob, int wins) {
    ResourceLocation id = parseMob(rawMob);
    EntityType<?> type = id == null ? null : ForgeRegistries.ENTITY_TYPES.getValue(id);
    if (id == null || type == null) {
      ctx.getSource().sendFailure(ok("unknown mob id '" + rawMob + "'"));
      return 0;
    }
    boolean hostile = type.getCategory() == MobCategory.MONSTER;
    int required = BestiaryProgress.required(id, hostile);
    BestiaryProgress.setWins(target, id, wins);
    SpellLearnMod.LEARNING.debugRefreshBestiary(target);
    int left = Math.max(0, required - wins);
    ctx.getSource()
        .sendSuccess(
            () ->
                ok(
                    "wins "
                        + id
                        + " for "
                        + name(target)
                        + " = "
                        + wins
                        + "/"
                        + required
                        + " (left "
                        + left
                        + ")"),
            false);
    return 1;
  }

  private static int resetWins(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
    BestiaryProgress.resetWins(target);
    SpellLearnMod.LEARNING.debugRefreshBestiary(target);
    ctx.getSource().sendSuccess(() -> ok("bestiary wins reset for " + name(target)), false);
    return 1;
  }

  private static int refreshBestiary(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
    SpellLearnMod.LEARNING.debugRefreshBestiary(target);
    ctx.getSource().sendSuccess(() -> ok("bestiary response resent to " + name(target)), false);
    return 1;
  }

  private static int openExam(
      CommandContext<CommandSourceStack> ctx,
      ServerPlayer target,
      String rawSkill,
      String rawSelector) {
    IeltsSkill skill = IeltsSkill.parse(rawSkill);
    if (skill == null) {
      ctx.getSource()
          .sendFailure(ok("unknown exam '" + rawSkill + "' (use writing, reading or listening)"));
      return 0;
    }
    String selector = rawSelector == null ? "" : rawSelector.strip();
    String examMode = SpellLearnMod.LEARNING.examMode(target);
    if (skill == IeltsSkill.SPEAKING && !"de".equals(examMode)) {
      ctx.getSource()
          .sendFailure(
              ok("English speaking has no standalone screen; use writing, reading or listening"));
      return 0;
    }
    if (!selector.isBlank() && skill != IeltsSkill.WRITING) {
      ctx.getSource().sendFailure(ok("selector only applies to writing (task1|task2|<promptId>)"));
      return 0;
    }
    if (!selector.isBlank()) {
      boolean task = "task1".equalsIgnoreCase(selector) || "task2".equalsIgnoreCase(selector);
      if (!task && IeltsOfflineBank.indexOfWritingId(selector) < 0) {
        ctx.getSource()
            .sendFailure(
                ok(
                    "unknown writing prompt '"
                        + selector
                        + "' (use task1, task2 or a prompt id like t1-q3-01)"));
        return 0;
      }
      selector = task ? selector.toLowerCase(java.util.Locale.ROOT) : selector;
    }
    SpellLearnMod.openDebugPracticeExam(target, skill, selector);
    String shown = selector.isBlank() ? skill.label : skill.label + " · " + selector;
    ctx.getSource().sendSuccess(() -> ok("opening " + shown + " exam for " + name(target)), false);
    return 1;
  }

  private static int info(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
    ctx.getSource().sendSuccess(() -> ok(SpellLearnMod.LEARNING.debugSummary(target)), false);
    return 1;
  }

  private static ResourceLocation parseMob(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String s = raw.strip().toLowerCase(java.util.Locale.ROOT);
    if (!s.contains(":")) {
      s = "minecraft:" + s;
    }
    return ResourceLocation.tryParse(s);
  }
}
