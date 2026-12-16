package com.spelllearn.mod.learning.client;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** The single learning command: /learn opens the K Codex. All actions live in the menu. */
public final class LearningCommands {
  private LearningCommands() {}

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("learn")
            .executes(
                c -> {
                  LearningClient.openScreen();
                  return 1;
                }));
  }
}
