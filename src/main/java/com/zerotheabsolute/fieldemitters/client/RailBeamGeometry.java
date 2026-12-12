package com.zerotheabsolute.fieldemitters.client;

import com.zerotheabsolute.fieldemitters.EmitterEntity;
import com.zerotheabsolute.fieldemitters.CornerRailBlock;
import com.zerotheabsolute.fieldemitters.RailGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Field vertices are attached to the same moving apertures as the hardware. */
final class RailBeamGeometry {
  static final float START = -.5f + RailHardwareRenderer.APERTURE_DEPTH;

  private RailBeamGeometry() {}

  static float end(EmitterEntity.Link link) {
    return link.length() + .5f - RailHardwareRenderer.APERTURE_DEPTH;
  }

  /** Stable material coordinates prevent the lattice restarting when the server rebuilds a link. */
  static EmitterEntity.Link materialLink(EmitterEntity emitter, EmitterEntity.Link link) {
    var ports = RailGeometry.ports(emitter.getBlockState());
    var target = endpoint(emitter, link.target());
    // Keep the second coordinate upright on both wall axes. The aperture carries
    // this same basis through a quarter turn, even while its endpoints are moving.
    var normal = ports.size() == 2 || target != null && target.getBlockState().getBlock() instanceof CornerRailBlock
        ? link.normal()
        : link.dz() != 0 ? Direction.Axis.X : Direction.Axis.Z;
    return new EmitterEntity.Link(link.target(), link.dx(), link.dz(), link.ground(), link.dy(),
        normal, true, link.inward(), true, link.width(), link.acrossSign());
  }

  static Surface surface(EmitterEntity emitter, EmitterEntity.Link link, double time) {
    var port = Direction.getNearest(link.dx(), link.dy(), link.dz());
    var across = Vec3.atLowerCornerOf(link.across().getNormal());
    var source = emitter.getBlockPos();
    var a = aperture(emitter, source, port, across, time);
    var b = aperture(emitter, link.target(), port.getOpposite(), across, time);
    var along = new Vec3(link.dx(), link.dy(), link.dz());
    if (a == null) a = new RailHardwareRenderer.Aperture(new Vec3(.5,.5,.5).add(along.scale(START)), across);
    if (b == null) b = new RailHardwareRenderer.Aperture(new Vec3(.5,.5,.5).add(along.scale(end(link))), across);
    var c = link.width() > 1
        ? aperture(emitter, source.relative(link.across(), link.width() - 1), port, across, time) : null;
    var d = link.width() > 1
        ? aperture(emitter, link.target().relative(link.across(), link.width() - 1), port.getOpposite(), across, time) : null;
    return new Surface(START, end(link), link.width(), a.center(), b.center(), a.across(), b.across(),
        c == null ? a.center().add(across.scale(link.width() - 1)) : c.center(),
        d == null ? b.center().add(across.scale(link.width() - 1)) : d.center());
  }

  private static RailHardwareRenderer.Aperture aperture(EmitterEntity source, BlockPos pos,
      Direction port, Vec3 across, double time) {
    var emitter = endpoint(source, pos);
    if (emitter == null || !emitter.isRail()) return null;
    var aperture = RailHardwareRenderer.aperture(emitter, port, across, time);
    if (aperture == null) return null;
    return new RailHardwareRenderer.Aperture(aperture.center()
        .add(Vec3.atLowerCornerOf(pos.subtract(source.getBlockPos()))), aperture.across());
  }

  private static EmitterEntity endpoint(EmitterEntity source, BlockPos pos) {
    var entity = pos.equals(source.getBlockPos()) ? source
        : FieldRenderClock.preview(source)
            ? source.network == null ? null : source.network.stream()
                .filter(e -> e.getBlockPos().equals(pos)).findFirst().orElse(null)
            : source.getLevel().getBlockEntity(pos);
    return entity instanceof EmitterEntity emitter ? emitter : null;
  }

  record Surface(float start, float end, int width, Vec3 near, Vec3 far,
      Vec3 nearAcross, Vec3 farAcross, Vec3 nearOuter, Vec3 farOuter) {
    Vec3 axis(float along) {
      double t = net.minecraft.util.Mth.clamp((along - start) / (end - start), 0, 1);
      return width > 1 ? nearOuter.subtract(near).lerp(farOuter.subtract(far), t).normalize()
          : nearAcross.lerp(farAcross, t).normalize();
    }

    Vec3 point(float along, float across) {
      double t = (along - start) / (end - start);
      var centre = near.lerp(far, t);
      if (width > 1) return centre.lerp(nearOuter.lerp(farOuter, t), across / (width - 1));
      // Normalize the interpolated direction so independently moving ends cannot pinch the beam.
      return centre.add(axis(along).scale(across));
    }

    boolean twisted() { return nearAcross.dot(farAcross) < .999 || width > 1
        && near.subtract(far).subtract(nearOuter.subtract(farOuter)).lengthSqr() > .000001; }
  }
}
