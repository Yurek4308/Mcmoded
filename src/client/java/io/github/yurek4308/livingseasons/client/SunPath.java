package io.github.yurek4308.livingseasons.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where the sun stands. Many shader packs tilt its way across the sky, and what belongs to the sun has to follow. */
final class SunPath {
	private static final int CHECK_INTERVAL = 40;

	private static boolean broken = !FabricLoader.getInstance().isModLoaded("iris");
	private static float tilt;
	private static int countdown;

	private SunPath() {
	}

	static void tick() {
		if (broken || countdown-- > 0) {
			return;
		}
		countdown = CHECK_INTERVAL;
		tilt = 0.0F;
		if (!ShaderSupport.isActive()) {
			return;
		}
		try {
			Object manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager").invoke(null);
			Object pipeline = manager.getClass().getMethod("getPipelineNullable").invoke(manager);
			if (pipeline != null) {
				tilt = (Float) Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline").getMethod("getSunPathRotation").invoke(pipeline);
			}
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			broken = true;
		}
	}

	/** Turns a direction from the plane around the sun, with the sun straight above, into the sky. */
	static Vec3 toSky(float sunAngle, float x, float y, float z) {
		Vector3f turned = new Quaternionf().rotateY(-Mth.HALF_PI).rotateZ(tilt * Mth.DEG_TO_RAD).rotateX(sunAngle).transform(new Vector3f(x, y, z));
		return new Vec3(turned.x, turned.y, turned.z);
	}
}
