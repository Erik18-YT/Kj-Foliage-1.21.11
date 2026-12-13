package com.khaojee05.kjgrass.fabric;

import com.khaojee05.kjgrass.GrassConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

public final class KJGrassModMenu implements ModMenuApi {
   public ConfigScreenFactory<?> getModConfigScreenFactory() {
      return GrassConfigScreen::new;
   }
}
