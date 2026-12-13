package com.khaojee05.kjgrass;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class ConfigUi {
   static final int LINE = 10;

   private ConfigUi() {
   }

   static GrassConfig.Opt opt(String key) {
      for (GrassConfig.Opt o : GrassConfig.OPTIONS) {
         if (o.key().equals(key)) {
            return o;
         }
      }

      throw new IllegalArgumentException("no such option: " + key);
   }

   static Button toggle(int x, int y, int w, String name, Supplier<Boolean> get, Consumer<Boolean> set) {
      return toggle(x, y, w, 20, name, get, set);
   }

   static Button toggle(int x, int y, int w, int h, String name, Supplier<Boolean> get, Consumer<Boolean> set) {
      return Button.builder(label(name, get.get()), b -> {
         set.accept(!get.get());
         b.setMessage(label(name, get.get()));
         KJGrassClient.config.save();
         KJGrassClient.manager.markAllDirty();
      }).bounds(x, y, w, h).build();
   }

   static Component label(String name, boolean on) {
      return Component.literal(name + ": " + (on ? "ON" : "OFF"));
   }

   static List<String> wrap(Font tr, String text, int width) {
      List<String> out = new ArrayList<>();
      String line = "";

      for (String word : text.split(" ")) {
         String trial = line.isEmpty() ? word : line + " " + word;
         if (!line.isEmpty() && tr.width(trial) > width) {
            out.add(line);
            line = word;
         } else {
            line = trial;
         }
      }

      if (!line.isEmpty()) {
         out.add(line);
      }

      return out;
   }

   static final class OptSlider extends AbstractSliderButton {
      private final GrassConfig.Opt opt;

      OptSlider(int x, int y, int w, int h, GrassConfig.Opt opt) {
         super(x, y, w, h, Component.empty(), norm(opt));
         this.opt = opt;
         this.updateMessage();
      }

      private static double norm(GrassConfig.Opt opt) {
         double v = opt.get().apply(KJGrassClient.config).floatValue();
         return (v - opt.min()) / (opt.max() - opt.min());
      }

      protected void updateMessage() {
         float v = this.opt.get().apply(KJGrassClient.config);
         boolean whole = this.opt.max() >= 30.0F;
         String s = whole ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.2f", v);
         this.setMessage(Component.literal(this.opt.label() + ": " + s));
      }

      protected void applyValue() {
         float v = (float)(this.opt.min() + this.value * (this.opt.max() - this.opt.min()));
         this.opt.set().accept(KJGrassClient.config, v);
         KJGrassClient.config.sanitize();
      }

      public void onRelease(MouseButtonEvent event) {
         super.onRelease(event);
         KJGrassClient.manager.markAllDirty();
      }
   }
}
