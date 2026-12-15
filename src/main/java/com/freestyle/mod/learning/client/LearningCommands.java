package com.freestyle.mod.learning.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** Client-side /learn command. It never evaluates answers locally; the server owns that. */
public final class LearningCommands {
  private LearningCommands() {}

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    LiteralArgumentBuilder<CommandSourceStack> root =
        Commands.literal("learn")
            .executes(
                c -> {
                  LearningClient.openScreen();
                  return 1;
                });
    root.then(
        Commands.literal("book")
            .executes(
                c -> {
                  LearningClient.openScreen();
                  return 1;
                }));
    root.then(
        Commands.literal("cast")
            .executes(
                c -> {
                  LearningClient.quickCast();
                  return 1;
                }));
    root.then(
        Commands.literal("voice")
            .executes(
                c -> {
                  LearningClient.startVoice();
                  return 1;
                }));
    root.then(
        Commands.literal("type")
            .executes(
                c -> {
                  LearningClient.openCastScreen();
                  return 1;
                }));
    root.then(
        Commands.literal("theory")
            .executes(
                c -> {
                  LearningClient.openTheory();
                  return 1;
                }));
    root.then(
        Commands.literal("skills")
            .executes(
                c -> {
                  LearningClient.openSkillBook();
                  return 1;
                }));
    root.then(
        Commands.literal("grimoire")
            .executes(
                c -> {
                  LearningClient.openSkillBook();
                  return 1;
                }));
    root.then(
        Commands.literal("course")
            .executes(
                c -> {
                  LearningClient.openCourse();
                  return 1;
                }));
    root.then(
        Commands.literal("kurs")
            .executes(
                c -> {
                  LearningClient.openCourse();
                  return 1;
                }));
    root.then(
        Commands.literal("listening")
            .executes(
                c -> {
                  LearningClient.openCourseListening();
                  return 1;
                }));
    root.then(
        Commands.literal("speaking")
            .executes(
                c -> {
                  LearningClient.openCourseSpeaking();
                  return 1;
                }));
    root.then(
        Commands.literal("en")
            .executes(
                c -> {
                  LearningClient.sendSetTrack("en");
                  return 1;
                }));
    root.then(
        Commands.literal("de")
            .executes(
                c -> {
                  LearningClient.sendSetTrack("de");
                  return 1;
                }));
    root.then(
        Commands.literal("debug")
            .executes(
                c -> {
                  LearningClient.sendSetDebug(!LearningClient.isDebug());
                  return 1;
                })
            .then(
                Commands.literal("on")
                    .executes(
                        c -> {
                          LearningClient.sendSetDebug(true);
                          return 1;
                        }))
            .then(
                Commands.literal("off")
                    .executes(
                        c -> {
                          LearningClient.sendSetDebug(false);
                          return 1;
                        })));
    root.then(
        Commands.literal("arena")
            .executes(
                c -> {
                  LearningClient.sendArena();
                  return 1;
                }));
    root.then(
        Commands.literal("sync")
            .executes(
                c -> {
                  LearningClient.syncIeltsMistakes();
                  return 1;
                }));
    root.then(
        Commands.literal("mobs")
            .executes(
                c -> {
                  LearningClient.openMobCodex();
                  return 1;
                }));
    root.then(
        Commands.literal("stats")
            .executes(
                c -> {
                  LearningClient.requestStats();
                  return 1;
                }));
    root.then(
        Commands.literal("reset")
            .executes(
                c -> {
                  LearningClient.resetConfirmHint();
                  return 1;
                })
            .then(
                Commands.literal("confirm")
                    .executes(
                        c -> {
                          LearningClient.resetProgress();
                          return 1;
                        })));
    root.then(
        Commands.literal("help")
            .executes(
                c -> {
                  LearningClient.showHelp();
                  return 1;
                }));
    root.then(
        Commands.literal("program")
            .executes(
                c -> {
                  LearningClient.showProgram();
                  return 1;
                })
            .then(
                Commands.literal("en")
                    .executes(
                        c -> {
                          LearningClient.sendSetProgram("en");
                          return 1;
                        }))
            .then(
                Commands.literal("de")
                    .executes(
                        c -> {
                          LearningClient.sendSetProgram("de");
                          return 1;
                        }))
            .then(
                Commands.literal("both")
                    .executes(
                        c -> {
                          LearningClient.sendSetProgram("both");
                          return 1;
                        })));
    dispatcher.register(root);
  }
}
