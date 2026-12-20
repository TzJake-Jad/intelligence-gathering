package com.tzjakejad.intelligencegathering.timer;

import com.tzjakejad.intelligencegathering.model.CurrentMeeting;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;

/**
 * Tells a gangster actually appearing apart from one that was already there and merely came into
 * view. {@code NpcSpawned} fires for both: when a meeting spawns, but also when the player walks
 * into range of a meeting already under way, hops onto a world mid-meeting, or reloads the scene.
 * Only the first of those says anything about the spawn schedule.
 *
 * <p>The test: an NPC that spawns within {@link #VIEW_MARGIN_TILES} of where the player stood on the
 * previous tick would already have been in view then, had it existed. The server streams NPCs
 * within about 15 tiles, and the margin leaves room for both the player and the NPC to have moved
 * a tile or two since. Straight after a scene load nothing is trusted, because every NPC in the
 * new scene arrives as a spawn at once.
 *
 * <p>Client thread only.
 */
@Singleton
public class SpawnObserver
{
	/** Comfortably inside the ~15-tile NPC streaming range, allowing for a tick of movement. */
	static final int VIEW_MARGIN_TILES = 12;

	/** How far from the meeting's anchor tile a gangster can spawn and still belong to it. */
	static final int ANCHOR_RADIUS_TILES = 12;

	/** Ticks of continuous scene before spawns are trusted; NPCs re-stream on the first after a load. */
	private static final int SETTLE_TICKS = 2;

	/**
	 * Meetings whose scheduled appearances are this close are the same meeting: a board re-read can
	 * shift the time by a minute or so, while real meetings are a whole rotation apart.
	 */
	private static final long SAME_MEETING_MS = CurrentMeeting.ROTATION_MS / 2;

	private WorldPoint previousPlayerLocation;
	private int settledTicks;

	/** Scheduled appearance of the meeting a gang NPC has already been seen at; 0 for none yet. */
	private long meetingSeenMs;

	/** Call at the end of every game tick with where the player is now. */
	public void onTick(WorldPoint playerLocation)
	{
		previousPlayerLocation = playerLocation;
		settledTicks = playerLocation == null ? 0 : settledTicks + 1;
	}

	/** Call on any hop, load, login or disconnect: the next round of spawns is the scene refilling. */
	public void onSceneReset()
	{
		previousPlayerLocation = null;
		settledTicks = 0;
	}

	/**
	 * Whether a gang NPC spawning at {@code npcLocation} genuinely just appeared at the meeting
	 * anchored at {@code anchor}. Must be called before this tick's {@link #onTick}, which is the
	 * order RuneLite delivers them in: NPC updates are processed before {@code GameTick} fires.
	 */
	public boolean isFreshSpawn(WorldPoint npcLocation, WorldPoint anchor)
	{
		WorldPoint previous = previousPlayerLocation;
		if (previous == null || settledTicks < SETTLE_TICKS || npcLocation == null || anchor == null)
		{
			return false;
		}
		// distanceTo is Chebyshev and returns Integer.MAX_VALUE across planes, so a player on the
		// floor below an upstairs meeting never counts: NPCs on another floor may not be streamed.
		return npcLocation.distanceTo2D(anchor) <= ANCHOR_RADIUS_TILES
			&& previous.distanceTo(npcLocation) <= VIEW_MARGIN_TILES;
	}

	/**
	 * Whether a gang NPC spawning at {@code npcLocation} is the meeting scheduled for
	 * {@code appearanceMs} starting. Only the first gang NPC seen at a meeting can be: if that one was
	 * already up when it came into view, the meeting began out of sight, and anything appearing there
	 * later (a respawn, a straggler) would put the spawn minutes late. The rest of the gangsters that
	 * arrive on the starting tick are turned away too, as repeats.
	 *
	 * <p>The caller must only pass NPCs seen while this meeting could be starting, so a previous
	 * meeting's gangsters never mark this one as already up.
	 */
	public boolean isMeetingStart(WorldPoint npcLocation, WorldPoint anchor, long appearanceMs)
	{
		if (npcLocation == null || anchor == null || npcLocation.distanceTo2D(anchor) > ANCHOR_RADIUS_TILES)
		{
			return false;
		}
		if (meetingSeenMs != 0 && Math.abs(appearanceMs - meetingSeenMs) < SAME_MEETING_MS)
		{
			return false;
		}
		// Kept through hops and scene loads: the meeting is up on every world at once.
		meetingSeenMs = appearanceMs;
		return isFreshSpawn(npcLocation, anchor);
	}
}
