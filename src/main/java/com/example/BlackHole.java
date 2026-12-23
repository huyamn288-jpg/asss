package com.example;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.math.Transformation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

// Phases:
//  FALL    : comes from far away (drawn at VIEW distance until it is close)
//  ACTIVE  : lands, digs a round crater, sucks in blocks from all sides (including above)
//  SHRINK  : once everything is sucked in, the hole gets smaller and smaller
//  BOOM    : a shockwave goes out from the center, destroying everything up to BOOM_RADIUS
//  DONE
public final class BlackHole {

	private static final int PH_FALL = 0, PH_ACTIVE = 1, PH_SHRINK = 2, PH_BOOM = 3, PH_DONE = 4;

	private static final double CORE_RADIUS = 6.0;
	private static final double RING_SIZE = 16.0;     // thin bright photon ring just outside the core
	private static final double DISK_SIZE = 64.0;     // flat glowing accretion disk
	private static final double HALO_SIZE = 44.0;     // soft white glow
	private static final double DISK_INNER = 8.0;
	private static final double DISK_OUTER = 24.0;
	private static final double VIEW = 200.0;

	private static final int FALL_TICKS = 200;
	private static final int SPAWN_TICKS = 800;
	private static final int SHRINK_TICKS = 120;
	private static final int BOOM_TICKS = 200;  // 10 seconds: spread out so the server does not freeze
	private static final double BOOM_RADIUS = 160.0;
	private static final double SUCK_RADIUS = 60.0;
	private static final double PULL = 4.5;
	private static final int PICKUPS_PER_TICK = 12;   // blocks picked up from the world each tick
	private static final int SCAN_UP = 40;            // how high above the ground it looks for blocks
	private static final int SCAN_DOWN = 3;

	private static final double CRATER_MAX = 80.0;
	private static final double CRATER_DEPTH = 12.0;
	private static final int CRATER_TICKS = 1200;
	private static final int THROWN_BLOCKS = 60;

	private static class Piece {
		double x, y, z, vx, vy, vz;
		final BlockState state;
		Piece(double x, double y, double z, BlockState state) {
			this.x = x; this.y = y; this.z = z; this.state = state;
		}
	}

	private static class Hole {
		final ServerLevel level;
		final Vec3 start;
		final Vec3 target;
		final ServerPlayer player;
		final RandomSource random;
		final List<Display.ItemDisplay> displays = new ArrayList<>();
		final List<Piece> pieces = new ArrayList<>();
		Display.ItemDisplay core;
		Display.ItemDisplay ring;
		Display.ItemDisplay disk;
		Display.ItemDisplay halo;
		Vec3 center;
		int age = 0;
		int phase = PH_FALL;
		int phaseAge = 0;
		int impactAge = -1;
		double craterR = 0;
		double boomR = 0;
		double scale = 1.0;
		boolean displaysGone = false;

		Hole(ServerLevel level, Vec3 start, Vec3 target, ServerPlayer player) {
			this.level = level;
			this.start = start;
			this.target = target;
			this.player = player;
			this.random = level.getRandom();
			this.center = start;
		}
	}

	private static final
