package com.zerotheabsolute.fieldemitters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zerotheabsolute.fieldemitters.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.util.Map;
import java.util.List;
import java.util.WeakHashMap;

/** Fixed face guides carry a rotating projector; Bridge mode raises only its carriage. */
final class RailHardwareRenderer {
  private static final float BRIDGE_LIFT = .435f;
  private static final float BRIDGE_APERTURE = .0606f;
  private static final float CORNER_CENTRE = .59f;
  static final float APERTURE_DEPTH = RailGeometry.APERTURE_DEPTH;
  private static final Map<EmitterEntity, RailMotion> MOTIONS = new WeakHashMap<>();

  private static final Map<List<Direction>, Mount> MOUNTS = new java.util.concurrent.ConcurrentHashMap<>();
  private static final Map<BlockState, RailMotion.Pose[]> TARGETS = new java.util.concurrent.ConcurrentHashMap<>();
  private record Rest(boolean corner, RailMotion.Pose pose) {}
  private static final Map<Rest, Joints> REST = new java.util.concurrent.ConcurrentHashMap<>();

  static void clear() {
    MOTIONS.clear();
    RailMotor.clear();
  }

  private record Mount(Matrix4f matrix, Vector3f up, boolean corner) {
    Matrix4f arm(int arm) {
      return new Matrix4f().translation(corner && arm == 0 ? CORNER_CENTRE : 0,
          corner && arm == 1 ? CORNER_CENTRE : 0, 0)
          .rotateZ(arm == 0 ? 0 : -(float)Math.PI / 2);
    }
  }

  private static Mount mount(BlockState block) {
    return mount(RailGeometry.ports(block));
  }

  private static Mount mount(List<Direction> ports) {
    return MOUNTS.computeIfAbsent(ports, RailHardwareRenderer::createMount);
  }

  private static Mount createMount(List<Direction> ports) {
    var first = ports.get(0);
    var y = direction(first);
    Vector3f x, z;
    boolean corner = ports.size() == 2;
    if (corner) { x = direction(ports.get(1)); z = new Vector3f(x).cross(y); }
    else {
      z = first.getAxis() == Direction.Axis.Y ? new Vector3f(0,0,1) : new Vector3f(0,1,0);
      x = new Vector3f(y).cross(z);
    }
    var origin = new Vector3f(.5f, .5f, .5f).fma(-.5f, y);
    if (corner) origin.fma(-.5f, x);
    var matrix = new Matrix4f().setColumn(0, new Vector4f(x,0))
        .setColumn(1, new Vector4f(y,0)).setColumn(2, new Vector4f(z,0))
        .setColumn(3, new Vector4f(origin,1));
    return new Mount(matrix, z, corner);
  }

  static void updated(EmitterEntity emitter) {
    if (!emitter.isRail() || emitter.getLevel() == null) return;
    double time = FieldRenderClock.time(emitter, 0);
    if (FieldRenderClock.age(emitter, time) >= HardwareAssembly.duration(emitter)) motion(emitter, time);
    else MOTIONS.remove(emitter);
  }

  private static RailMotion motion(EmitterEntity emitter, double time) {
    var target = targetPose(emitter.getBlockState(), emitter.controls);
    var motion = MOTIONS.get(emitter);
    if (motion == null) {
      motion = new RailMotion(target, time);
      MOTIONS.put(emitter, motion);
    } else if (!motion.target().equals(target)) {
      // All members use the authoritative edit tick, even across a small client clock skew.
      double started = emitter.railMotionAt >= time - RailMotion.DURATION && emitter.railMotionAt <= time + 5
          ? emitter.railMotionAt : Math.floor(time);
      motion.target(target, started);
      if (emitter.controls.sounds) RailMotor.move(emitter, started);
    }
    return motion;
  }

  static RailMotion.Pose targetPose(BlockState block, ControlSettings settings) {
    var poses = TARGETS.computeIfAbsent(block, RailHardwareRenderer::targets);
    return poses[settings.railNormal * 2 + (settings.railCentered ? 1 : 0)];
  }

  private static RailMotion.Pose[] targets(BlockState block) {
    var ports = RailGeometry.ports(block);
    var poses = new RailMotion.Pose[6];
    var settings = new ControlSettings();
    for (int i = 0; i < poses.length; i++) {
      settings.railNormal = i / 2;
      poses[i] = targetPose(ports, RailGeometry.normal(settings, block, ports.get(0)), i % 2 == 1);
    }
    return poses;
  }

  static RailMotion.Pose targetPose(List<Direction> ports, Direction.Axis normal, boolean centered) {
    var first = ports.get(0);
    var mount = mount(ports);
    boolean horizontal = normal == Direction.Axis.Y;
    var baseNormal = first.getAxis() == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
    // Opposing rails turn in the same world-space direction so their beam never twists shut.
    float angle = mount.corner || normal == baseNormal ? 0 : quarterTurn(first);
    float height = horizontal && !centered ? BRIDGE_LIFT * mount.up.y : 0;
    float aperture = height == 0 ? 0 : BRIDGE_APERTURE * mount.up.y;
    return new RailMotion.Pose(angle, height, aperture);
  }

  private static float quarterTurn(Direction port) {
    return (float)Math.PI / 2 * port.getAxisDirection().getStep()
        * (port.getAxis() == Direction.Axis.Z ? -1 : 1);
  }

  /** World-aligned aperture position and width direction, relative to this block. */
  record Aperture(Vec3 center, Vec3 across) {}

  static Aperture aperture(EmitterEntity emitter, Direction port, Vec3 referenceAcross, double time) {
    return aperture(emitter.getBlockState(), pose(emitter, time), port, referenceAcross);
  }

  static Aperture aperture(BlockState block, RailMotion.Pose state, Direction port, Vec3 referenceAcross) {
    return aperture(RailGeometry.ports(block), state, port, referenceAcross);
  }

  static Aperture aperture(List<Direction> ports, RailMotion.Pose state, Direction port, Vec3 referenceAcross) {
    var mount = mount(ports);
    int arm = ports.indexOf(port);
    if (arm < 0) return null;
    var basis = mount.arm(arm);
    var base = new Matrix4f(mount.matrix).mul(basis);
    var reference = base.transformDirection(new Vector3f(1,0,0));
    // A corner fixes the material plane. A straight endpoint may be turned a quarter rotation
    // from its resting frame, so compare the corresponding edges in that plane.
    if (!mount.corner && Math.abs(reference.x * referenceAcross.x + reference.y * referenceAcross.y
        + reference.z * referenceAcross.z) < .5)
      reference = new Matrix4f(base).rotateY(quarterTurn(port)).transformDirection(new Vector3f(1,0,0));
    float sign = reference.x * referenceAcross.x + reference.y * referenceAcross.y
        + reference.z * referenceAcross.z < 0 ? -1 : 1;
    var transform = base.translate(0,0,state.height()).rotateY(state.angle())
        .translate(0,0,state.aperture());
    var center = transform.transformPosition(new Vector3f(0,APERTURE_DEPTH,0));
    var across = transform.transformDirection(new Vector3f(sign,0,0));
    return new Aperture(vector(center), vector(across));
  }

  /** The pose the chunk mesh may show, or null while the rail assembles or moves. */
  static RailMotion.Pose settled(EmitterEntity emitter, double time) {
    if (FieldRenderClock.age(emitter, time) < HardwareAssembly.duration(emitter)) return null;
    var motion = motion(emitter, time);
    return motion.settled(time) ? motion.target() : null;
  }

  private record Joints(Matrix4f[] carriage, Matrix4f[] rotor, Matrix4f[] lens) {
    Matrix4f get(String joint) {
      if (joint.equals("fixed")) return null;
      int arm = joint.endsWith("1") ? 1 : 0;
      return joint.startsWith("carriage") ? carriage[arm] : joint.startsWith("aperture") ? lens[arm] : rotor[arm];
    }
  }

  private static Joints joints(Mount mount, RailMotion.Pose state) {
    Matrix4f[] carriage = new Matrix4f[2], rotor = new Matrix4f[2], lens = new Matrix4f[2];
    for (int arm = 0; arm < (mount.corner ? 2 : 1); arm++) {
      var basis = mount.arm(arm);
      var inverse = new Matrix4f(basis).invert();
      carriage[arm] = new Matrix4f(basis).translate(0,0,state.height()).mul(inverse);
      rotor[arm] = new Matrix4f(basis).translate(0,0,state.height()).rotateY(state.angle()).mul(inverse);
      lens[arm] = new Matrix4f(basis).translate(0,0,state.height()).rotateY(state.angle())
          .translate(0,0,state.aperture()).mul(inverse);
    }
    return new Joints(carriage, rotor, lens);
  }

  /** Block-space frame of the rail's mesh. */
  static Matrix4f mountMatrix(BlockState block) { return new Matrix4f(mount(block).matrix); }

  /** Mount-frame matrix of each moving joint in one pose; null for the fixed frame. */
  static java.util.function.Function<String, Matrix4f> jointMatrices(BlockState block, RailMotion.Pose state) {
    return joints(mount(block), state)::get;
  }

  private static RailMotion.Pose pose(EmitterEntity emitter, double time) {
    int duration = HardwareAssembly.duration(emitter);
    double age = FieldRenderClock.age(emitter, time);
    if (age < duration || FieldRenderClock.preview(emitter)) {
      var target = targetPose(emitter.getBlockState(), emitter.controls);
      return RailMotion.deploy(target, age - (duration - RailMotion.DURATION));
    }
    return motion(emitter, time).sample(time);
  }

  static void render(EmitterEntity emitter, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
    double time = FieldRenderClock.time(emitter, partial);
    var mount = mount(emitter.getBlockState());
    boolean all = HardwareChunks.drawAll(emitter, time);
    var state = pose(emitter, time);
    var joints = all ? joints(mount, state) : REST.computeIfAbsent(new Rest(mount.corner, state),
        key -> joints(mount, key.pose));
    pose.pushPose(); matrix(pose, mount.matrix);
    MechanicalModel.get(HardwareAssembly.model(emitter)).render((float)FieldRenderClock.age(emitter,time), time,
        RailActivation.progress(emitter, time) > 0 && FieldRenderClock.age(emitter,time) >= HardwareAssembly.duration(emitter), emitter.color,
        pose, buffers, light, overlay, (joint, stack) -> {
          var matrix = joints.get(joint);
          if (matrix != null) matrix(stack, matrix);
          return true;
        }, !all, FieldVisuals.finish(emitter));
    pose.popPose();
  }
  private static Vector3f direction(Direction d) { return new Vector3f(d.getStepX(), d.getStepY(), d.getStepZ()); }
  private static Vec3 vector(Vector3f v) { return new Vec3(v.x,v.y,v.z); }
  private static void matrix(PoseStack pose, org.joml.Matrix4f matrix) {
    pose.mulPoseMatrix(matrix);
    pose.last().normal().mul(new org.joml.Matrix3f(matrix).invert().transpose());
  }

}
