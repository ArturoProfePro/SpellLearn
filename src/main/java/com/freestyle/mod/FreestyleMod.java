package com.freestyle.mod;

import com.freestyle.mod.client.ClientEvents;
import com.freestyle.mod.learning.net.LearningNet;
import com.freestyle.mod.learning.server.LearningDebugCommands;
import com.freestyle.mod.learning.server.LearningService;
import com.freestyle.mod.net.Net;
import com.freestyle.mod.server.BattleManager;
import com.freestyle.mod.server.ServerJudge;
import com.freestyle.mod.server.WorldSetup;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig.Type;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("freestyle")
public class FreestyleMod {
  public static final String MODID = "freestyle";
  public static final Logger LOGGER = LoggerFactory.getLogger("Freestyle");
  public static final LearningService LEARNING = new LearningService();

  public FreestyleMod() {
    ModLoadingContext.get().registerConfig(Type.COMMON, Config.SPEC);
    Net.init();
    LearningNet.init();
    FreestyleSounds.init(FMLJavaModLoadingContext.get().getModEventBus());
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
