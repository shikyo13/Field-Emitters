package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** The same preview as the tuner, driven by the lesson playhead for pausing and seeking. */
public final class MaterialLesson {
  private AppearancePreview preview;
  private ControlSettings settings;
  private int scene=-1;

  public void render(GuiGraphics g, boolean response, int step, double seconds) {
    int id=response?4+step:step;
    if (id!=scene) {
      scene=id;
      var block=id==5?FieldEmitters.EMITTER.get():id==6?FieldEmitters.RAIL.get():FieldEmitters.TOWER.get();
      var source=new EmitterEntity(BlockPos.ZERO,block.defaultBlockState());
      source.setLevel(Minecraft.getInstance().level);
      settings=new ControlSettings();
      settings.dome=true;
      settings.railNormal=1;
      settings.pattern=switch(id) {
        case 0 -> FieldVisuals.AURORA;
        case 2 -> FieldVisuals.STARS;
        case 3 -> FieldVisuals.PRISM;
        case 4 -> FieldVisuals.GLASS;
        case 5 -> FieldVisuals.FLUX;
        case 6 -> FieldVisuals.CIRCUIT;
        case 7 -> FieldVisuals.OCEAN;
        default -> FieldVisuals.LIQUID;
      };
      settings.weather=id==4;
      settings.environment=id==7;
      settings.shelter=id==4;
      settings.finish=id==1?3:1;
      preview=new AppearancePreview(source,settings);
    }
    int finish=id==1 ? Math.min(6,(int)(seconds / 1.5)) : 0;
    if(id==1)settings.finish=seconds<10.5 ? finish : 3;
    preview.hardware=id==1;
    preview.yaw=(float)(-24+Math.sin(seconds*.59)*23);
    preview.night=id!=1;
    if (id==0) settings.palette=seconds<3?0:3;
    if (id==4) settings.weather=seconds>.6;
    float t=(float)seconds;
    int color=id==3?0xC587FD:id==6?0x5EFECA:0x58CBFF;
    if(id==1) {
      preview.yaw=-22;
      t=seconds<10.5 ? .5f : 1.1f+(float)(seconds-10.5);
    }
    preview.lesson(g,t,id,color);
    String heading=switch(id) {
      case 1 -> "hardware";
      case 2 -> "library";
      case 3 -> "quality";
      case 4,5,6,7 -> "response";
      default -> "field";
    };
    String[] labels=switch(id) {
      case 0 -> new String[]{"palette0","impact","palette3","apply"};
      case 1 -> new String[]{"folded","finish"+settings.finish,"replay","inventory"};
      case 2 -> new String[]{"name","save","load","apply"};
      case 3 -> new String[]{"quality1","quality2","quality4","detail"};
      case 4 -> new String[]{"weather","shelter","apply"};
      case 5 -> new String[]{"passage","passageSound","quiet"};
      case 6 -> new String[]{"footsteps","apply"};
      default -> new String[]{"approach","environment","apply"};
    };
    var font=Minecraft.getInstance().font;
    g.fill(270,0,480,180,0xFF101F2F);
    String page=id==2?UiText.text(ControlTab.PRESETS.translationKey())+" / "+SetupScreen.text("looks"):
        AppearanceScreen.text(heading);
    g.drawString(font,font.plainSubstrByWidth(page,187),282,17,0xFF9DE4FC,false);
    int highlight=Math.min(labels.length-1,(int)(seconds/1.5));
    if(id==1)highlight=seconds<10.5?1:seconds<14.5?2:3;
    for(int i=0;i<labels.length;i++) {
      String caption=switch(labels[i]) {
        case "shelter" -> UiText.text(ControlTab.FIELD.translationKey())+" / "+AppearanceScreen.text(labels[i]);
        case "passageSound" -> UiText.text(ControlTab.SOUNDS.translationKey())+" / "+AppearanceScreen.text(labels[i]);
        case "quiet" -> AppearanceScreen.text("quality")+" / "+AppearanceScreen.text(labels[i]);
        case "apply" -> SetupScreen.text("applyNetwork");
        case "save" -> SetupScreen.text("savePreset");
        default -> AppearanceScreen.text(labels[i]);
      };
      var button=new FieldButton(280,36+i*26,190,22,Component.literal(caption),
          b->{},i==highlight);
      button.render(g,-100,-100,0);
    }
    String title=id==1?UiText.text("block.fieldemitters.projection_tower"):
        UiText.text("screen.fieldemitters.control.pattern",
            UiText.text("screen.fieldemitters.control."+ControlSettings.PATTERNS.get(settings.pattern)));
    if(id==1 && seconds<10.5)title=(finish+1)+" / 7   "+AppearanceScreen.text("finish"+finish);
    g.drawString(font,font.plainSubstrByWidth(title,186),283,155,0xFFCBDEED,false);
  }
}
