package com.tzjakejad.intelligencegathering.timer;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class SpawnObserverTest
{
	private static final WorldPoint ANCHOR = new WorldPoint(1650, 3726, 0);
	private static final long MIN = 60_000L;
	private static final long APPEARANCE = 1_800_000_000_000L;

	private static SpawnObserver settledAt(WorldPoint player)
	{
		SpawnObserver observer = new SpawnObserver();
		observer.onTick(player);
		observer.onTick(player);
		return observer;
	}

	@Test
	public void spawnBesideAWaitingPlayerCounts()
	{
		SpawnObserver observer = settledAt(ANCHOR.dx(4));
		assertTrue(observer.isFreshSpawn(ANCHOR.dx(1), ANCHOR));
	}

	@Test
	public void gangsterComingIntoViewDoesNotCount()
	{
		// Player approaching from 20 tiles off: the gangster was there all along, out of view.
		SpawnObserver observer = settledAt(ANCHOR.dx(20));
		assertFalse(observer.isFreshSpawn(ANCHOR.dx(2), ANCHOR));
	}

	@Test
	public void spawnsStraightAfterASceneLoadDoNotCount()
	{
		SpawnObserver observer = settledAt(ANCHOR);
		observer.onSceneReset();
		assertFalse(observer.isFreshSpawn(ANCHOR, ANCHOR));

		// One tick after the load is still the scene refilling.
		observer.onTick(ANCHOR);
		assertFalse(observer.isFreshSpawn(ANCHOR, ANCHOR));

		observer.onTick(ANCHOR);
		assertTrue(observer.isFreshSpawn(ANCHOR, ANCHOR));
	}

	@Test
	public void playerOnAnotherFloorDoesNotCount()
	{
		SpawnObserver observer = settledAt(new WorldPoint(ANCHOR.getX(), ANCHOR.getY(), 1));
		assertFalse(observer.isFreshSpawn(ANCHOR, ANCHOR));
	}

	@Test
	public void theFirstGangsterOfAWatchedMeetingIsItsStart()
	{
		SpawnObserver observer = settledAt(ANCHOR.dx(4));
		assertTrue(observer.isMeetingStart(ANCHOR.dx(1), ANCHOR, APPEARANCE));
		// The rest of the gang arriving on the same tick are the same start.
		assertFalse(observer.isMeetingStart(ANCHOR.dx(2), ANCHOR, APPEARANCE));
	}

	@Test
	public void aLateArrivalAtAMeetingAlreadyUpIsNotItsStart()
	{
		// Walking up to a meeting already under way: its gangsters come into view, not fresh.
		SpawnObserver observer = settledAt(ANCHOR.dx(20));
		assertFalse(observer.isMeetingStart(ANCHOR.dx(2), ANCHOR, APPEARANCE));

		// Standing right at it when another gangster appears (a respawn, say): still not the start.
		observer.onTick(ANCHOR);
		observer.onTick(ANCHOR);
		assertFalse(observer.isMeetingStart(ANCHOR.dx(1), ANCHOR, APPEARANCE + 2 * MIN));
	}

	@Test
	public void theNextMeetingCanStartAgain()
	{
		SpawnObserver observer = settledAt(ANCHOR.dx(4));
		assertTrue(observer.isMeetingStart(ANCHOR.dx(1), ANCHOR, APPEARANCE));
		assertTrue(observer.isMeetingStart(ANCHOR.dx(1), ANCHOR, APPEARANCE + 30 * MIN));
	}

	@Test
	public void aMeetingSeenUpStaysSeenAcrossAHop()
	{
		SpawnObserver observer = settledAt(ANCHOR.dx(20));
		assertFalse(observer.isMeetingStart(ANCHOR.dx(2), ANCHOR, APPEARANCE));

		observer.onSceneReset();
		observer.onTick(ANCHOR);
		observer.onTick(ANCHOR);
		assertFalse(observer.isMeetingStart(ANCHOR.dx(1), ANCHOR, APPEARANCE));
	}

	@Test
	public void npcFarFromTheMeetingDoesNotCount()
	{
		WorldPoint elsewhere = ANCHOR.dx(30);
		SpawnObserver observer = settledAt(elsewhere);
		assertFalse(observer.isFreshSpawn(elsewhere.dx(1), ANCHOR));
	}
}
