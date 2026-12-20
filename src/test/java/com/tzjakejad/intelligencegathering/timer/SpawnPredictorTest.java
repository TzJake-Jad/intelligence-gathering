package com.tzjakejad.intelligencegathering.timer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpawnPredictorTest
{
	private static final long MIN = 60_000L;
	private static final long T0 = 1_800_000_000_000L;

	@Test
	public void noPredictionBeforeAnySpawn()
	{
		assertNull(new SpawnPredictor().predict(T0, 0));
	}

	@Test
	public void oneSpawnAssumesTheNominalInterval()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0);

		SpawnPredictor.Prediction p = predictor.predict(T0 + 2 * MIN, 25 * MIN);
		assertFalse(p.isMeasured());
		assertEquals(30 * MIN, p.getIntervalMs());
		assertEquals(T0 + 30 * MIN, p.getNextSpawnMs());
		assertEquals(T0 + 5 * MIN, p.getBoardUpdateMs());
	}

	@Test
	public void twoSpawnsMeasureTheInterval()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		long interval = 30 * MIN + 12_000;
		predictor.recordSpawn(T0);
		predictor.recordSpawn(T0 + interval);

		SpawnPredictor.Prediction p = predictor.predict(T0 + interval + MIN, 0);
		assertTrue(p.isMeasured());
		assertEquals(interval, p.getIntervalMs());
		assertEquals(T0 + 2 * interval, p.getNextSpawnMs());
		assertEquals("an unknown lead leaves the board time unset", 0, p.getBoardUpdateMs());
	}

	@Test
	public void aMissedSpawnIsDividedOut()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		long interval = 30 * MIN + 6_000;
		predictor.recordSpawn(T0);
		// The one in between was missed.
		predictor.recordSpawn(T0 + 2 * interval);

		SpawnPredictor.Prediction p = predictor.predict(T0 + 2 * interval, 0);
		assertEquals(2, p.getCyclesMeasured());
		assertEquals(interval, p.getIntervalMs());
	}

	@Test
	public void aBadLatestSightingIsOutvoted()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0);
		predictor.recordSpawn(T0 + 30 * MIN);
		predictor.recordSpawn(T0 + 60 * MIN);
		predictor.recordSpawn(T0 + 90 * MIN);
		// Recorded two minutes late. Going by the first and latest spawns alone, this would stretch
		// the interval to 30:30 and push the next spawn 2.5 minutes late.
		predictor.recordSpawn(T0 + 122 * MIN);

		SpawnPredictor.Prediction p = predictor.predict(T0 + 123 * MIN, 0);
		assertEquals(30 * MIN, p.getIntervalMs());
		assertEquals(4, p.getCyclesMeasured());
		assertEquals(T0 + 150 * MIN, p.getNextSpawnMs());
	}

	@Test
	public void aBadFirstSightingIsOutvoted()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0 + 2 * MIN);
		predictor.recordSpawn(T0 + 30 * MIN);
		predictor.recordSpawn(T0 + 60 * MIN);
		predictor.recordSpawn(T0 + 90 * MIN);
		predictor.recordSpawn(T0 + 120 * MIN);

		SpawnPredictor.Prediction p = predictor.predict(T0 + 121 * MIN, 0);
		assertEquals(30 * MIN, p.getIntervalMs());
		assertEquals(T0 + 150 * MIN, p.getNextSpawnMs());
	}

	@Test
	public void aMissedSpawnMidSessionKeepsTheNumbering()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		long interval = 30 * MIN + 10_000;
		predictor.recordSpawn(T0);
		predictor.recordSpawn(T0 + interval);
		// The third was missed.
		predictor.recordSpawn(T0 + 3 * interval);

		SpawnPredictor.Prediction p = predictor.predict(T0 + 3 * interval + MIN, 0);
		assertEquals(3, p.getCyclesMeasured());
		assertEquals(interval, p.getIntervalMs());
		assertEquals(T0 + 4 * interval, p.getNextSpawnMs());
	}

	@Test
	public void theSpawnJustWatchedIsNeverTheNextOne()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0);
		predictor.recordSpawn(T0 + 30 * MIN);
		predictor.recordSpawn(T0 + 60 * MIN);
		// Seen 6 seconds early, so the fitted schedule puts this cycle a few seconds after it.
		predictor.recordSpawn(T0 + 90 * MIN - 6_000);

		SpawnPredictor.Prediction p = predictor.predict(T0 + 90 * MIN - 5_000, 0);
		assertTrue("next spawn is a cycle on, not the one just watched", p.getNextSpawnMs() > T0 + 110 * MIN);
	}

	@Test
	public void theSameMeetingSeenAgainIsIgnored()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		assertTrue(predictor.recordSpawn(T0));
		// Hopped to another world while the same meeting was up.
		assertFalse(predictor.recordSpawn(T0 + 40_000));
		assertEquals(1, predictor.getSpawnsSeen());
	}

	@Test
	public void nextSpawnSkipsPastSpawnsWhenNoneWereWatched()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0);
		predictor.recordSpawn(T0 + 30 * MIN);

		// An hour and a bit later, with nothing watched since.
		SpawnPredictor.Prediction p = predictor.predict(T0 + 95 * MIN, 0);
		assertEquals(T0 + 120 * MIN, p.getNextSpawnMs());
	}

	@Test
	public void nextSpawnIsStrictlyInTheFuture()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0);

		// Exactly at a predicted spawn, the next one is a full interval on.
		assertEquals(T0 + 60 * MIN, predictor.predict(T0 + 30 * MIN, 0).getNextSpawnMs());
	}

	@Test
	public void resetForgetsEverything()
	{
		SpawnPredictor predictor = new SpawnPredictor();
		predictor.recordSpawn(T0);
		predictor.reset();

		assertEquals(0, predictor.getSpawnsSeen());
		assertNull(predictor.predict(T0, 0));
		// And the next sighting starts afresh rather than being judged against the forgotten one.
		assertTrue(predictor.recordSpawn(T0 + MIN));
	}
}
