package com.tzjakejad.intelligencegathering.timer;

import com.tzjakejad.intelligencegathering.model.CurrentMeeting;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Singleton;
import lombok.Value;

/**
 * Predicts upcoming meeting spawns from spawns actually watched this login session.
 *
 * <p>The schedule is nominally every 30 minutes, but it is not locked to the wall clock: board
 * reads logged hours apart drift by tens of seconds against a fixed 30:00. So rather than trust
 * the constant, this measures the interval from the spawns observed. Each spawn is numbered by the
 * cycle it fell in, so a missed spawn (or several) just leaves a gap in the numbering, and the
 * schedule is fitted through all of them.
 *
 * <p>The fit is median-based: the interval is the median of the intervals between every pair of
 * spawns, and the schedule's offset the median of where each spawn puts it. With two spawns that
 * is exactly the interval between them; from three on, one bad sighting is outvoted rather than
 * averaged in, so it can't skew every prediction for the rest of the session.
 *
 * <p>Pure state and arithmetic; deciding what counts as an observed spawn is the caller's job.
 * Synchronised because spawns are recorded on the client thread and read by the Swing panel.
 */
@Singleton
public class SpawnPredictor
{
	/** The interval assumed until a second spawn has been seen. */
	public static final long NOMINAL_INTERVAL_MS = CurrentMeeting.ROTATION_MS;

	/**
	 * Sightings closer together than this are the same meeting seen twice, for instance after
	 * hopping to another world mid-meeting. Half a cycle, so no real interval can fall inside it.
	 */
	private static final long SAME_MEETING_MS = NOMINAL_INTERVAL_MS / 2;

	/** Spawn times in the order seen, which is also time order: anything earlier is refused. */
	private final List<Long> spawns = new ArrayList<>();

	/**
	 * Record a watched spawn.
	 *
	 * @return true if it was recorded, false if it was a repeat sighting of the latest meeting
	 *     or arrived out of order
	 */
	public synchronized boolean recordSpawn(long spawnMs)
	{
		if (!spawns.isEmpty() && spawnMs - spawns.get(spawns.size() - 1) < SAME_MEETING_MS)
		{
			return false;
		}
		spawns.add(spawnMs);
		return true;
	}

	/** Forget every observation, e.g. after a bad sighting or on logout. */
	public synchronized void reset()
	{
		spawns.clear();
	}

	public synchronized int getSpawnsSeen()
	{
		return spawns.size();
	}

	/**
	 * @param leadMs how long before a spawn the notice board starts showing it, or 0 if unknown
	 * @return the prediction, or null until at least one spawn has been observed
	 */
	public synchronized Prediction predict(long nowMs, long leadMs)
	{
		if (spawns.isEmpty())
		{
			return null;
		}

		// Times relative to the first spawn, numbered by cycle. Drift is seconds a cycle, so rounding
		// against the nominal interval can't miscount within a session.
		long firstMs = spawns.get(0);
		int n = spawns.size();
		long[] offsets = new long[n];
		long[] cycles = new long[n];
		for (int i = 0; i < n; i++)
		{
			offsets[i] = spawns.get(i) - firstMs;
			cycles[i] = Math.round((double) offsets[i] / NOMINAL_INTERVAL_MS);
		}
		long lastCycle = cycles[n - 1];

		long intervalMs = NOMINAL_INTERVAL_MS;
		if (lastCycle > 0)
		{
			List<Double> slopes = new ArrayList<>();
			for (int i = 0; i < n; i++)
			{
				for (int j = i + 1; j < n; j++)
				{
					// Two sightings numbered into the same cycle can only be from a bad one; they
					// say nothing about the interval.
					if (cycles[j] != cycles[i])
					{
						slopes.add((double) (offsets[j] - offsets[i]) / (cycles[j] - cycles[i]));
					}
				}
			}
			intervalMs = Math.round(median(slopes));
		}

		List<Double> origins = new ArrayList<>();
		for (int i = 0; i < n; i++)
		{
			origins.add((double) (offsets[i] - cycles[i] * intervalMs));
		}
		long originMs = firstMs + Math.round(median(origins));

		// The first spawn strictly after now, and never the cycle already watched: the fitted time
		// of the latest spawn can sit a few seconds after the moment it was actually seen.
		long elapsed = nowMs - originMs;
		long cycle = Math.max(Math.floorDiv(elapsed, intervalMs) + 1, lastCycle + 1);
		long nextSpawnMs = originMs + cycle * intervalMs;
		long boardUpdateMs = leadMs > 0 ? nextSpawnMs - leadMs : 0;

		return new Prediction(n, (int) lastCycle, intervalMs, spawns.get(n - 1), nextSpawnMs, boardUpdateMs);
	}

	private static double median(List<Double> values)
	{
		Collections.sort(values);
		int mid = values.size() / 2;
		return values.size() % 2 == 1 ? values.get(mid) : (values.get(mid - 1) + values.get(mid)) / 2;
	}

	@Value
	public static class Prediction
	{
		/** Distinct meetings watched spawning this session. */
		int spawnsSeen;

		/** Cycles the measured interval spans; 0 while the interval is still the nominal 30:00. */
		int cyclesMeasured;

		long intervalMs;

		long lastSpawnMs;

		/** The next predicted spawn, always in the future relative to the time predicted for. */
		long nextSpawnMs;

		/** When the board should switch to that spawn's meeting; 0 when the lead is unknown. */
		long boardUpdateMs;

		/** Whether the interval was measured rather than assumed. */
		public boolean isMeasured()
		{
			return cyclesMeasured > 0;
		}
	}
}
