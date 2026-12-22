package io.github.yurek4308.livingseasons.smoke;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;

/**
 * A scene that belongs to one part of the mod and knows everything about itself. The player stands at a place relative
 * to the valley, or wherever {@link #start} takes them when there is none.
 */
final class Extra {
	final String name;
	final int ticks;
	boolean hasPlace;
	int x;
	int y;
	int z;
	float yaw;
	float pitch;
	boolean photo = true;
	boolean gui;
	boolean withShaders;
	CameraType camera = CameraType.FIRST_PERSON;
	Consumer<Stage> start = stage -> { };
	ObjIntConsumer<Minecraft> everyTick = (client, step) -> { };
	Consumer<Minecraft> check = client -> { };
	BooleanSupplier done = () -> false;

	Extra(String name, int ticks) {
		this.name = name;
		this.ticks = ticks;
	}

	/** Where to stand. The river runs along z = -19 to -9, the house stands at z = 0 and beyond, the ground is at y = 0. */
	Extra at(int x, int y, int z, float yaw, float pitch) {
		hasPlace = true;
		this.x = x;
		this.y = y;
		this.z = z;
		this.yaw = yaw;
		this.pitch = pitch;
		return this;
	}

	Extra noPhoto() {
		photo = false;
		return this;
	}

	/** With the hotbar, hearts and everything else on the screen. */
	Extra withGui() {
		gui = true;
		return this;
	}

	/** Also photographed with a shader pack. */
	Extra withShaders() {
		withShaders = true;
		return this;
	}

	/** Shows the player from the front. */
	Extra posing() {
		camera = CameraType.THIRD_PERSON_FRONT;
		return this;
	}

	Extra fromBehind() {
		camera = CameraType.THIRD_PERSON_BACK;
		return this;
	}

	/** Runs on the server before the player is moved. The player is a spectator unless this changes it. */
	Extra start(Consumer<Stage> start) {
		this.start = start;
		return this;
	}

	/** Runs on the client, with the number of ticks since the scene began. */
	Extra everyTick(ObjIntConsumer<Minecraft> everyTick) {
		this.everyTick = everyTick;
		return this;
	}

	/** Ends the scene early, as soon as this says so. */
	Extra until(BooleanSupplier done) {
		this.done = done;
		return this;
	}

	/** Runs on the client after the picture. Use {@link SmokeRun#problem} and {@link SmokeRun#check}. */
	Extra check(Consumer<Minecraft> check) {
		this.check = check;
		return this;
	}
}
