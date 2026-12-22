package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * A field that ends at an emitter. Only one end stores a field and its settings, so listing every
 * field at an emitter means looking at the emitters around it as well.
 */
record FieldConnection(EmitterEntity owner, EmitterEntity.Link link, BlockPos endpoint) {
  /** The emitter's own fields in their stored order, then the fields that arrive from others. */
  static List<FieldConnection> of(EmitterEntity emitter) {
    var all = new ArrayList<FieldConnection>();
    for (var link : emitter.links) all.add(new FieldConnection(emitter, link, link.target()));
    for (var owner : FieldRenderTracking.nearby(emitter.getLevel())) {
      if (owner.getBlockPos().equals(emitter.getBlockPos())) continue;
      for (var link : owner.links)
        if (link.target().equals(emitter.getBlockPos()))
          all.add(new FieldConnection(owner, link, owner.getBlockPos()));
    }
    return all;
  }

  /** True when every field here is crossed along the same axis. */
  static boolean shareAxis(List<FieldConnection> connections) {
    return connections.stream().map(connection -> connection.link.normal()).distinct().count() == 1;
  }

  /** True when this field is the one stored at an emitter under a target. */
  boolean stores(EmitterEntity emitter, BlockPos target) {
    return owner.getBlockPos().equals(emitter.getBlockPos()) && link.target().equals(target);
  }

  boolean custom() {return owner.overrides.containsKey(link.target());}
}
