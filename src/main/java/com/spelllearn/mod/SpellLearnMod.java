package com.spelllearn.mod;

import com.spelllearn.mod.client.ClientEvents;
import com.spelllearn.mod.learning.net.LearningNet;
import com.spelllearn.mod.learning.server.LearningDebugCommands;
import com.spelllearn.mod.learning.server.LearningService;
import com.spelllearn.mod.migration.LegacyMigration;
import com.spelllearn.mod.net.Net;
import com.spelllearn.mod.server.BattleManager;
import com.spelllearn.mod.server.ServerJudge;
import com.spelllearn.mod.server.WorldSetup;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig.Type;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("spelllearn")
public class SpellLearnMod {
  public static final String MODID = "spelllearn";
  public static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn");
  public static final LearningService LEARNING = new LearningService();

  /**
   * Operator debug bridge: opens a practice exam screen without learning code importing
   * BattleManager.
   */
  public static void openDebugPracticeExam(
      net.minecraft.server.level.ServerPlayer player,
      com.spelllearn.mod.battle.IeltsSkill skill,
      String selector) {
    BattleManager.openPracticeExam(player, skill, selector == null ? "" : selector);
  }

  public SpellLearnMod() {
    try {
      LegacyMigration.migrateStartup(FMLPaths.CONFIGDIR.get(), FMLPaths.GAMEDIR.get());
    } catch (Throwable t) {
      LOGGER.warn("Legacy file migration skipped: {}", t.toString());
    }
    ModLoadingContext.get().registerConfig(Type.COMMON, Config.SPEC);
    Net.init();
    LearningNet.init();
    SpellLearnSounds.init(FMLJavaModLoadingContext.get().getModEventBus());
    MinecraftForge.EVENT_BUS.register(LEARNING);
    MinecraftForge.EVENT_BUS.register(BattleManager.class);
    MinecraftForge.EVENT_BUS.register(WorldSetup.class);
    MinecraftForge.EVENT_BUS.register(ServerJudge.class);
    MinecraftForge.EVENT_BUS.addListener(LearningDebugCommands::onRegister);
    if (FMLEnvironment.dist == Dist.CLIENT) {
      ClientEvents.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
  }
}
