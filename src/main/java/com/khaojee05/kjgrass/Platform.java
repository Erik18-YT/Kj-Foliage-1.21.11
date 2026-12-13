package com.khaojee05.kjgrass;

import java.nio.file.Path;

public interface Platform {
   Path configDir();

   boolean isModLoaded(String var1);
}
