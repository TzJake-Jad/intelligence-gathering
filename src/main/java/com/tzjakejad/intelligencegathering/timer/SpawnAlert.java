package com.tzjakejad.intelligencegathering.timer;

import com.tzjakejad.intelligencegathering.IntelligenceGatheringConfig;
import com.tzjakejad.intelligencegathering.model.CurrentMeeting;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.Notifier;
import net.runelite.client.config.Notification;

/**
 * Fires a notification when the side panel's "Spawns" countdown reaches the configured number of
 * minutes. Called every game tick.
 *
 * <p>It fires on the countdown <em>crossing</em> the threshold, not on it being under the threshold.
 * A board read with less time left than that is read at the board itself, where an alert would
 * only be noise. Re-reading the board creates a new meeting with an anchor that can move by up
 * to a minute, so meetings are matched by appearance time within a window rather than exactly,
 * which stops a re-read after the alert from firing it a second time.
 */
@Singleton
public class SpawnAlert
{
	/** Two meetings whose appearance times are this close are the same meeting re-read. */
	private static final long SAME_MEETING_MS = 5 * 60_000L;

	/** A crossing older than this (the client was frozen, say) is too stale to announce. */
	private static final long GRACE_MS = 60_000L;

	private final Notifier notifier;

	/** Appearance time of the meeting waiting for its alert; 0 when nothing is armed. */
	private long armedForMs;

	/** Appearance time of the last meeting alerted for. */
	private long firedForMs;

	@Inject
	public SpawnAlert(Notifier notifier)
	{
		this.notifier = notifier;
	}

	public void check(CurrentMeeting meeting, IntelligenceGatheringConfig config, long nowMs)
	{
		Notification notification = config.spawnNotification();
		if (meeting == null || !notification.isEnabled())
		{
			armedForMs = 0;
			return;
		}

		long appearanceMs = meeting.getScheduledAppearanceMs();
		if (sameMeeting(appearanceMs, firedForMs))
		{
			return;
		}

		int minutes = config.spawnAlertMinutes();
		long thresholdMs = minutes * 60_000L;
		long remainingMs = appearanceMs - nowMs;
		if (remainingMs > thresholdMs)
		{
			armedForMs = appearanceMs;
			return;
		}

		if (sameMeeting(appearanceMs, armedForMs) && remainingMs > thresholdMs - GRACE_MS)
		{
			notifier.notify(notification, message(meeting, minutes));
			firedForMs = appearanceMs;
			armedForMs = 0;
		}
	}

	private static boolean sameMeeting(long appearanceMs, long otherMs)
	{
		return otherMs != 0 && Math.abs(appearanceMs - otherMs) < SAME_MEETING_MS;
	}

	private static String message(CurrentMeeting meeting, int minutes)
	{
		String area = meeting.getLocation().getArea();
		if (minutes == 0)
		{
			return "The gang meeting in " + area + " is starting now.";
		}
		return "The gang meeting in " + area + " starts in " + minutes + (minutes == 1 ? " minute." : " minutes.");
	}
}
